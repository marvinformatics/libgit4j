package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * {@code git name-rev}, ported from git's {@code builtin/name-rev.c}: each reference is a tip, tags
 * before other references and older before newer, and a walk from each tip names every commit it
 * reaches as {@code tip~generation}, with {@code ^n} for the n-th parent of a merge, keeping the
 * better of two names by git's rules.
 */
final class NameRev {

  private static final int MERGE_TRAVERSAL_WEIGHT = 65535;
  private static final long CUTOFF_DATE_SLOP = 86400;
  private static final List<String> SHORTEN_RULES =
      List.of("%s", "refs/%s", "refs/tags/%s", "refs/heads/%s", "refs/remotes/%s", "refs/remotes/%s/HEAD");

  private record Tip(String name, Oid target, Oid commit, long taggerDate, boolean fromTag, boolean deref) {}

  private record CommitInfo(long date, List<Oid> parents) {}

  private static final class Name {
    String tip;
    long taggerDate;
    int generation;
    int distance;
    boolean fromTag;
  }

  private final Repository repository;
  private final Map<Oid, CommitInfo> commits = new HashMap<>();
  private final Map<Oid, Name> names = new HashMap<>();
  private long cutoff = Long.MIN_VALUE;

  private NameRev(Repository repository) {
    this.repository = repository;
  }

  static Optional<String> name(Repository repository, Oid id, NameRevOptions options) {
    return new NameRev(repository).nameOf(id, options);
  }

  private Optional<String> nameOf(Oid id, NameRevOptions options) {
    List<Tip> tips = tips(options);
    if (typeOf(id) != ObjectType.COMMIT) {
      return tips.stream().filter(tip -> tip.target().equals(id)).map(Tip::name).findFirst();
    }
    cutoff = commit(id).date() - CUTOFF_DATE_SLOP;
    tips.stream()
        .sorted(Comparator.comparing((Tip tip) -> !tip.fromTag()).thenComparingLong(Tip::taggerDate))
        .filter(tip -> tip.commit() != null)
        .forEach(this::walkFrom);
    Name name = names.get(id);
    if (name == null) {
      return Optional.empty();
    }
    return Optional.of(name.generation == 0 ? name.tip : stripDeref(name.tip) + "~" + name.generation);
  }

  private List<Tip> tips(NameRevOptions options) {
    List<String> all = repository.referenceNames(null).stream().sorted().toList();
    Set<String> existing = new HashSet<>(all);
    existing.add("HEAD");
    Set<String> excluded = new HashSet<>();
    for (String pattern : options.exclude()) {
      excluded.addAll(repository.referenceNames(pattern));
      excluded.addAll(repository.referenceNames("*/" + pattern));
    }
    Set<String> matched = new HashSet<>();
    Set<String> matchedOnlyInPart = new HashSet<>();
    for (String pattern : options.refs()) {
      Set<String> whole = new HashSet<>(repository.referenceNames(pattern));
      matched.addAll(whole);
      for (String reference : repository.referenceNames("*/" + pattern)) {
        matched.add(reference);
        if (!whole.contains(reference)) {
          matchedOnlyInPart.add(reference);
        }
      }
    }
    List<Tip> tips = new ArrayList<>();
    for (String reference : all) {
      if (options.tags() && !reference.startsWith("refs/tags/")
          || excluded.contains(reference)
          || !options.refs().isEmpty() && !matched.contains(reference)) {
        continue;
      }
      boolean shorten = options.tags() || matchedOnlyInPart.contains(reference);
      Oid target;
      try {
        target = repository.referenceNameToId(reference);
      } catch (GitException e) {
        if (e.code() != ErrorCode.NOT_FOUND) {
          throw e;
        }
        continue;
      }
      tips.add(tip(reference, shorten ? shortened(reference, existing) : withoutPrefix(reference), target));
    }
    return tips;
  }

  private Tip tip(String reference, String name, Oid target) {
    Oid object = target;
    ObjectType type = typeOf(object);
    long taggerDate = Long.MAX_VALUE;
    boolean deref = false;
    while (type == ObjectType.TAG) {
      try (Tag tag = repository.findTag(object)) {
        taggerDate = tag.tagger().map(tagger -> tagger.when().toEpochSecond()).orElse(0L);
        object = tag.targetId();
        type = tag.targetType();
        deref = true;
      }
    }
    if (type != ObjectType.COMMIT) {
      return new Tip(name, target, null, taggerDate, false, deref);
    }
    if (taggerDate == Long.MAX_VALUE) {
      taggerDate = commit(object).date();
    }
    return new Tip(name, target, object, taggerDate, reference.startsWith("refs/tags/"), deref);
  }

  private void walkFrom(Tip tip) {
    if (commit(tip.commit()).date() < cutoff) {
      return;
    }
    Name start = createOrUpdate(tip.commit(), tip.taggerDate(), 0, 0, tip.fromTag());
    if (start == null) {
      return;
    }
    start.tip = tip.deref() ? tip.name() + "^0" : tip.name();
    Deque<Oid> stack = new ArrayDeque<>();
    stack.push(tip.commit());
    while (!stack.isEmpty()) {
      Oid id = stack.pop();
      Name name = names.get(id);
      List<Oid> parents = commit(id).parents();
      List<Oid> toWalk = new ArrayList<>();
      for (int number = 1; number <= parents.size(); number++) {
        Oid parent = parents.get(number - 1);
        if (commit(parent).date() < cutoff) {
          continue;
        }
        boolean firstParent = number == 1;
        Name parentName =
            createOrUpdate(
                parent,
                tip.taggerDate(),
                firstParent ? name.generation + 1 : 0,
                name.distance + (firstParent ? 1 : MERGE_TRAVERSAL_WEIGHT),
                tip.fromTag());
        if (parentName != null) {
          parentName.tip = firstParent ? name.tip : parentTip(name, number);
          toWalk.add(parent);
        }
      }
      for (int i = toWalk.size() - 1; i >= 0; i--) {
        stack.push(toWalk.get(i));
      }
    }
  }

  private Name createOrUpdate(Oid commit, long taggerDate, int generation, int distance, boolean fromTag) {
    Name name = names.get(commit);
    if (name == null) {
      name = new Name();
      names.put(commit, name);
    } else if (!isBetter(name, taggerDate, generation, distance, fromTag)) {
      return null;
    }
    name.taggerDate = taggerDate;
    name.generation = generation;
    name.distance = distance;
    name.fromTag = fromTag;
    return name;
  }

  private static boolean isBetter(Name name, long taggerDate, int generation, int distance, boolean fromTag) {
    int nameDistance = effectiveDistance(name.distance, name.generation);
    int newDistance = effectiveDistance(distance, generation);
    if (fromTag && name.fromTag) {
      return nameDistance > newDistance;
    }
    if (name.fromTag != fromTag) {
      return fromTag;
    }
    if (nameDistance != newDistance) {
      return nameDistance > newDistance;
    }
    return name.taggerDate > taggerDate;
  }

  private static int effectiveDistance(int distance, int generation) {
    return distance + (generation > 0 ? MERGE_TRAVERSAL_WEIGHT : 0);
  }

  private static String parentTip(Name name, int number) {
    String tip = stripDeref(name.tip);
    return name.generation > 0 ? tip + "~" + name.generation + "^" + number : tip + "^" + number;
  }

  private static String stripDeref(String tip) {
    return tip.endsWith("^0") ? tip.substring(0, tip.length() - 2) : tip;
  }

  private static String withoutPrefix(String reference) {
    if (reference.startsWith("refs/heads/")) {
      return reference.substring("refs/heads/".length());
    }
    return reference.startsWith("refs/") ? reference.substring("refs/".length()) : reference;
  }

  private static String shortened(String reference, Set<String> existing) {
    for (int rule = SHORTEN_RULES.size() - 1; rule > 0; rule--) {
      String[] parts = SHORTEN_RULES.get(rule).split("%s", -1);
      if (!reference.startsWith(parts[0])
          || !reference.endsWith(parts[1])
          || reference.length() <= parts[0].length() + parts[1].length()) {
        continue;
      }
      String shortName = reference.substring(parts[0].length(), reference.length() - parts[1].length());
      boolean ambiguous = false;
      for (int other = 0; other < rule; other++) {
        ambiguous |= existing.contains(SHORTEN_RULES.get(other).replace("%s", shortName));
      }
      if (!ambiguous) {
        return shortName;
      }
    }
    return reference;
  }

  private CommitInfo commit(Oid id) {
    return commits.computeIfAbsent(
        id,
        key -> {
          try (Commit commit = repository.findCommit(key)) {
            return new CommitInfo(commit.committer().when().toEpochSecond(), commit.parentIds());
          }
        });
  }

  private ObjectType typeOf(Oid id) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(
          git2().git_object_lookup(
              out, repository.requireOpenPointer(), Native.allocateNativeOid(arena, id), git2().GIT_OBJECT_ANY()));
      MemorySegment object = Native.readPointer(out);
      try {
        return ObjectType.fromLibgit2(git2().git_object_type(object));
      } finally {
        git2().git_object_free(object);
      }
    }
  }
}
