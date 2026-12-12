package com.marvinformatics.libgit4j.it;

import static com.marvinformatics.libgit4j.it.GitCli.git;
import static com.marvinformatics.libgit4j.it.GitCli.gitWithInput;
import static org.assertj.core.api.Assertions.assertThat;

import com.marvinformatics.libgit4j.ObjectFormat;
import com.marvinformatics.libgit4j.Oid;
import com.marvinformatics.libgit4j.Repository;
import com.marvinformatics.libgit4j.Revwalk;
import com.marvinformatics.libgit4j.Sort;
import com.marvinformatics.libgit4j.it.FastImport.Entry;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.BeforeParameterizedClassInvocation;
import org.junit.jupiter.params.Parameter;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Walks a generated SHA-1 and SHA-256 history with {@link Revwalk#paths} and compares every walk
 * with {@code git rev-list -- <paths>}. Merges take each file from either parent or change it, so
 * many are TREESAME to one parent, where git's history simplification follows only that parent.
 * Commit times grow with each commit, since git and libgit2 may break ties in time differently.
 */
@BothFormats
class LogPathsIT {

  private static final long EPOCH = 1_700_000_000L;
  private static final List<String> FILES = List.of("f0", "f1", "f2", "d/g0", "d/g1");

  private static final Map<ObjectFormat, History> HISTORIES = new ConcurrentHashMap<>();

  @TempDir static Path root;

  @Parameter ObjectFormat format;

  private Path repository;
  private List<String> commits;
  private List<String> secondParents;

  record History(Path repository, List<String> commits, List<String> secondParents) {}

  @BeforeParameterizedClassInvocation
  static void generateAHistory(ObjectFormat format) {
    Path repository = root.resolve(format.name());
    String objectFormat = "--object-format=" + format.name().toLowerCase(Locale.ROOT);
    git(root, "init", "-q", "--bare", objectFormat, repository.toString());
    FastImport history = new FastImport();
    Map<String, Integer> blobs = new HashMap<>();
    List<Integer> commits = new ArrayList<>();
    List<Integer> secondParents = new ArrayList<>();
    Random random = new Random(11);
    List<Map<String, String>> contents = new ArrayList<>();
    for (int i = 0; i < 50; i++) {
      Map<String, String> files = new TreeMap<>();
      List<Integer> parents = new ArrayList<>();
      if (i == 0) {
        FILES.forEach(file -> files.put(file, "initial"));
      } else {
        int first = commits.size() - 1 - random.nextInt(Math.min(commits.size(), 3));
        parents.add(commits.get(first));
        files.putAll(contents.get(first));
        if (i > 4 && random.nextInt(4) == 0) {
          int second = random.nextInt(commits.size() - 1);
          if (second != first) {
            parents.add(commits.get(second));
            for (String file : FILES) {
              switch (random.nextInt(3)) {
                case 0 -> files.put(file, contents.get(second).get(file));
                case 1 -> files.put(file, "merge " + i);
                default -> {}
              }
            }
          }
        }
        if (parents.size() == 1) {
          for (int change = 0; change <= random.nextInt(2); change++) {
            files.put(FILES.get(random.nextInt(FILES.size())), "commit " + i);
          }
        }
      }
      contents.add(files);
      List<Entry> entries = new ArrayList<>();
      files.forEach(
          (path, content) -> entries.add(Entry.file("100644", path, blobs.computeIfAbsent(content, history::blob))));
      commits.add(history.commit("refs/heads/main", parents, entries, EPOCH + i * 3_600L, "commit " + i + "\n"));
      if (parents.size() == 2) {
        secondParents.add(parents.get(1));
      }
    }
    Map<Integer, String> ids = history.run(repository, root);
    List<String> commitIds = commits.stream().map(ids::get).toList();
    HISTORIES.put(format, new History(repository, commitIds, secondParents.stream().map(ids::get).toList()));
  }

  @BeforeEach
  void useTheGeneratedHistory() {
    History history = HISTORIES.get(format);
    repository = history.repository();
    commits = history.commits();
    secondParents = history.secondParents();
  }

  static List<List<String>> walks() {
    return List.of(
        List.of("--", "f0"),
        List.of("--", "f1"),
        List.of("--", "d"),
        List.of("--", "d/g1"),
        List.of("--", "f2", "d/g0"),
        List.of("--", "*1"),
        List.of("--first-parent", "--", "f0"),
        List.of("--reverse", "--", "d"),
        List.of("^#20", "--", "f1"),
        List.of("^#33", "--", "d/g0"),
        List.of("#12..main", "--", "f2"));
  }

  @ParameterizedTest
  @MethodSource("walks")
  void walksThePathsLikeGitRevList(List<String> arguments) {
    assertThat(ours(arguments)).isEqualTo(theirs(arguments)).isNotEmpty();
  }

  @Test
  void treatsAHiddenParentOfAMergeLikeGit() {
    assertThat(secondParents).hasSizeGreaterThan(3);
    for (String side : secondParents) {
      String sideTree = git(repository, "rev-parse", side + "^{tree}");
      String hiddenChild = commit(sideTree, List.of(side), EPOCH + 100 * 3_600L, 100);
      git(repository, "tag", "-f", "-a", "-m", "side", "side", side);
      String sideTag = git(repository, "rev-parse", "refs/tags/side");
      for (String file : FILES) {
        for (String hidden : List.of(side, hiddenChild, sideTag)) {
          List<String> arguments = List.of("^" + hidden, "--", file);
          assertThat(ours(arguments)).as("%s", arguments).isEqualTo(theirs(arguments));
        }
      }
    }
  }

  @Test
  void walksNothingForAPathNoCommitHasLikeGit() {
    assertThat(theirs(List.of("--", "missing"))).isEmpty();
    assertThat(ours(List.of("--", "missing"))).isEmpty();
  }

  @Test
  void hasMergesWhereGitSimplificationLeavesOutChangesFromTheOtherParent() {
    assertThat(theirs(List.of("--", "f0"))).isNotEqualTo(theirs(List.of("--full-history", "--", "f0")));
  }

  private List<String> theirs(List<String> arguments) {
    List<String> command = new ArrayList<>(List.of("rev-list"));
    if (arguments.stream().noneMatch(argument -> argument.contains(".."))) {
      command.add("main");
    }
    arguments.forEach(argument -> command.add(withIds(argument)));
    String output = git(repository, command.toArray(String[]::new));
    return output.isEmpty() ? List.of() : List.of(output.split("\n"));
  }

  private List<String> ours(List<String> arguments) {
    List<String> ours = new ArrayList<>();
    try (Repository opened = Repository.open(repository);
        Revwalk walk = opened.revwalk()) {
      int separator = arguments.indexOf("--");
      for (String argument : arguments.subList(0, separator)) {
        switch (argument) {
          case "--first-parent" -> walk.firstParentOnly();
          case "--reverse" -> walk.sorting(Set.of(Sort.REVERSE));
          default -> {
            if (argument.startsWith("^")) {
              walk.hide(Oid.fromString(withIds(argument.substring(1))));
            } else {
              walk.pushRange(withIds(argument).replace("main", "refs/heads/main"));
            }
          }
        }
      }
      if (arguments.stream().noneMatch(argument -> argument.contains(".."))) {
        walk.pushReference("refs/heads/main");
      }
      walk.paths(arguments.subList(separator + 1, arguments.size()));
      walk.forEach(id -> ours.add(id.toString()));
    }
    return ours;
  }

  private String withIds(String argument) {
    String withIds = argument;
    for (int i = commits.size() - 1; i >= 0; i--) {
      withIds = withIds.replace("#" + i, commits.get(i));
    }
    return withIds;
  }

  private String commit(String tree, List<String> parents, long time, int number) {
    StringBuilder content = new StringBuilder("tree " + tree + "\n");
    parents.forEach(parent -> content.append("parent ").append(parent).append('\n'));
    content.append("author A <a@example.com> ").append(time).append(" +0000\n");
    content.append("committer C <c@example.com> ").append(time).append(" +0000\n\n");
    content.append("commit ").append(number).append('\n');
    return gitWithInput(repository, content.toString(), "hash-object", "-t", "commit", "-w", "--stdin");
  }
}
