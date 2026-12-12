package com.marvinformatics.libgit4j.it;

import static com.marvinformatics.libgit4j.it.GitCli.git;
import static com.marvinformatics.libgit4j.it.GitCli.gitWithInput;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.marvinformatics.libgit4j.ErrorCode;
import com.marvinformatics.libgit4j.GitException;
import com.marvinformatics.libgit4j.NameRevOptions;
import com.marvinformatics.libgit4j.ObjectFormat;
import com.marvinformatics.libgit4j.Oid;
import com.marvinformatics.libgit4j.Repository;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.BeforeParameterizedClassInvocation;
import org.junit.jupiter.params.Parameter;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Names every object of a generated history with {@link Repository#nameRev} and compares each name
 * with {@code git name-rev --name-only}. The history has branches, merges of two and three parents,
 * clock skew, lightweight, annotated and nested tags, tags of a tree and remote-tracking branches.
 * No two references reaching the same commits share a date: git sorts them with the platform's
 * {@code qsort}, which breaks such ties differently on macOS and Linux.
 */
@BothFormats
class NameRevIT {

  private static final long EPOCH = 1_700_000_000L;

  private static final Map<ObjectFormat, List<String>> OBJECTS = new ConcurrentHashMap<>();

  @TempDir static Path root;
  @TempDir Path scratch;

  @Parameter ObjectFormat format;

  private Path repository;
  private List<String> objects;

  @BeforeParameterizedClassInvocation
  static void generateTheSharedHistory(ObjectFormat format) {
    OBJECTS.put(format, generateAHistory(root.resolve(format.name()), format));
  }

  @BeforeEach
  void useTheSharedHistory() {
    repository = root.resolve(format.name());
    objects = OBJECTS.get(format);
  }

  private static List<String> generateAHistory(Path repository, ObjectFormat format) {
    String objectFormat = "--object-format=" + format.name().toLowerCase(Locale.ROOT);
    git(repository.getParent(), "init", "-q", "--bare", objectFormat, repository.toString());
    FastImport history = new FastImport();
    Random random = new Random(7);
    List<Integer> commits = new ArrayList<>();
    for (int i = 0; i < 60; i++) {
      List<Integer> parents = new ArrayList<>();
      if (!commits.isEmpty()) {
        parents.add(commits.get(commits.size() - 1 - random.nextInt(Math.min(commits.size(), 4))));
      }
      int merged = random.nextInt(10) < 2 ? 1 + random.nextInt(2) : 0;
      for (int j = 0; j < merged && commits.size() > 1; j++) {
        Integer other = commits.get(random.nextInt(commits.size()));
        if (!parents.contains(other)) {
          parents.add(other);
        }
      }
      long skew = random.nextInt(10) == 0 ? -2 * 86_400 : random.nextInt(3) * 3_600;
      long time = EPOCH + i * 7_200L + skew;
      commits.add(history.commit("refs/heads/main", parents, List.of(), time, "commit " + i + "\n"));
    }
    Map<String, Integer> branches = new LinkedHashMap<>();
    branches.put("refs/heads/side", commits.get(41));
    branches.put("refs/heads/topic/a", commits.get(23));
    branches.put("refs/remotes/origin/main", commits.get(55));
    branches.put("refs/remotes/origin/v1", commits.get(12));
    branches.put("refs/tags/light", commits.get(30));
    branches.put("refs/tags/v0", commits.get(5));
    branches.forEach(history::reset);
    Map<Integer, String> ids = history.run(repository, repository.getParent());
    List<String> commitIds = commits.stream().map(ids::get).toList();
    String tree = git(repository, "rev-parse", commitIds.getFirst() + "^{tree}");
    Map<String, String> tags = new LinkedHashMap<>();
    tags.put("refs/tags/old-tree", tag(repository, "old-tree", tree, "tree", EPOCH));
    tags.put("refs/tags/v1", tag(repository, "v1", commitIds.get(17), "commit", EPOCH + 50 * 7_200L));
    tags.put("refs/tags/v2", tag(repository, "v2", commitIds.get(35), "commit", EPOCH + 52 * 7_200L));
    tags.put("refs/tags/v2-again", tag(repository, "v2-again", commitIds.get(35), "commit", EPOCH + 51 * 7_200L));
    String v3 = tag(repository, "v3", commitIds.get(48), "commit", EPOCH + 10 * 7_200L);
    tags.put("refs/tags/v3", v3);
    String v4 = tag(repository, "v4", commitIds.get(44), "commit", EPOCH + 11 * 7_200L);
    tags.put("refs/tags/v4-nested", tag(repository, "v4-nested", v4, "tag", EPOCH + 9 * 7_200L));
    StringBuilder updates = new StringBuilder();
    tags.forEach((name, target) -> updates.append("create ").append(name).append(' ').append(target).append('\n'));
    gitWithInput(repository, updates.toString(), "update-ref", "--stdin");
    List<String> objects = new ArrayList<>(commitIds);
    objects.addAll(List.of(tree, v3, tags.get("refs/tags/old-tree")));
    return List.copyOf(objects);
  }

  static List<List<String>> optionSets() {
    return List.of(
        List.of(),
        List.of("--tags"),
        List.of("--refs=v*"),
        List.of("--refs=refs/heads/*"),
        List.of("--refs=*", "--refs=origin/*"),
        List.of("--refs=refs/tags/v*", "--refs=light"),
        List.of("--exclude=tags/*"),
        List.of("--tags", "--exclude=v2-*"),
        List.of("--refs=*", "--exclude=*main"));
  }

  @ParameterizedTest
  @MethodSource("optionSets")
  void namesEveryObjectLikeGitNameRev(List<String> arguments) {
    assertThat(namesLikeGit(arguments)).anyMatch(name -> name.contains("~"));
  }

  @Test
  void namesThroughASymbolicReferenceAndSkipsADanglingOneLikeGit() {
    useAHistoryOfItsOwn();
    git(repository, "symbolic-ref", "refs/remotes/origin/HEAD", "refs/remotes/origin/main");
    git(repository, "symbolic-ref", "refs/remotes/origin/gone", "refs/heads/missing");

    assertThat(namesLikeGit(List.of("--exclude=refs/remotes/origin/main")))
        .anyMatch(name -> name.startsWith("remotes/origin/HEAD"))
        .noneMatch(name -> name.contains("gone"));
  }

  @Test
  void matchesNoReferenceWithAGlobOutsideRefsLikeGit() throws IOException {
    useAHistoryOfItsOwn();
    String main = git(repository, "rev-parse", "refs/heads/main");
    Files.writeString(scratch.resolve("leak"), main + "\n");

    assertThat(namesLikeGit(List.of("--refs=../*"))).containsOnly("undefined");
    try (Repository opened = Repository.open(repository)) {
      assertThat(opened.referenceNames("../*")).isEmpty();
      assertThat(opened.referenceNames("refs/../../*")).isEmpty();
    }
  }

  private List<String> namesLikeGit(List<String> arguments) {
    NameRevOptions options = new NameRevOptions();
    List<String> refs = new ArrayList<>();
    List<String> exclude = new ArrayList<>();
    for (String argument : arguments) {
      if (argument.equals("--tags")) {
        options.tags(true);
      } else if (argument.startsWith("--refs=")) {
        refs.add(argument.substring("--refs=".length()));
      } else {
        exclude.add(argument.substring("--exclude=".length()));
      }
    }
    options.refs(refs).exclude(exclude);
    List<String> expected = new ArrayList<>();
    for (String object : objects) {
      List<String> command = new ArrayList<>(List.of("name-rev", "--name-only"));
      command.addAll(arguments);
      command.add(object);
      expected.add(git(repository, command.toArray(String[]::new)));
    }

    List<String> ours = new ArrayList<>();
    try (Repository opened = Repository.open(repository)) {
      for (String object : objects) {
        ours.add(opened.nameRev(Oid.fromString(object), options).orElse("undefined"));
      }
    }

    assertThat(ours).isEqualTo(expected);
    return ours;
  }

  @Test
  void refusesAnIdThatNamesNoObject() {
    String missing = "1".repeat(format == ObjectFormat.SHA1 ? 40 : 64);

    try (Repository opened = Repository.open(repository)) {
      assertThatThrownBy(() -> opened.nameRev(Oid.fromString(missing)))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));
    }
  }

  private void useAHistoryOfItsOwn() {
    repository = scratch.resolve("history");
    objects = generateAHistory(repository, format);
  }

  private static String tag(Path repository, String name, String object, String type, long time) {
    String content =
        "object " + object + "\ntype " + type + "\ntag " + name + "\ntagger T <t@example.com> " + time + " +0000\n\n"
            + name + "\n";
    return gitWithInput(repository, content, "hash-object", "-t", "tag", "-w", "--stdin");
  }
}
