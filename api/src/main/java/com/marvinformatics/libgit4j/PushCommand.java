package com.marvinformatics.libgit4j;

import java.util.ArrayList;
import java.util.List;

/** {@link Git#push()} and {@link Git#push(PushOptions)}: git's {@code push.default=simple} unless told otherwise. */
final class PushCommand {

  private final Git git;
  private final PushOptions options;

  PushCommand(Git git, PushOptions options) {
    this.git = git;
    this.options = options;
  }

  PushResult call() {
    String remoteName = options.remote();
    List<String> refspecs = new ArrayList<>(options.refspecs());
    List<String> pushed = new ArrayList<>();
    if (refspecs.isEmpty()) {
      String branch = git.currentBranch("push");
      String destination = branch;
      if (remoteName == null && git.hasUpstream(branch)) {
        remoteName = git.upstreamRemote(branch);
        destination = git.upstreamMerge(branch);
        if (!destination.equals(branch)) {
          throw Git.error(
              ErrorCode.INVALID,
              ErrorClass.REFERENCE,
              "The upstream branch of your current branch does not match the name of your current branch");
        }
      } else if (remoteName == null) {
        remoteName = "origin";
        refspecs.add(GitCommandLine.shortName(branch));
      }
      pushed.add(branch + ":" + destination);
    } else {
      if (remoteName == null) {
        remoteName = git.upstreamRemoteOrOrigin();
      }
      refspecs.forEach(refspec -> pushed.add(fullRefspec(refspec)));
    }
    List<String> forced = pushed.stream()
        .map(refspec -> options.isForce() && !refspec.startsWith("+") ? "+" + refspec : refspec)
        .toList();
    List<PushUpdate> updates = new ArrayList<>();
    String url;
    try (Remote destination = git.repo().findRemote(remoteName)) {
      FetchOptions network = options.fetchOptions() != null ? options.fetchOptions() : git.fetchOptions();
      destination.push(forced, network.recordingPushUpdates(updates));
      url = destination.pushUrl() != null ? destination.pushUrl() : destination.url();
    }
    List<String> arguments = new ArrayList<>(List.of("push"));
    if (options.isForce()) {
      arguments.add("--force");
    }
    if (options.remote() != null || !refspecs.isEmpty()) {
      arguments.add(remoteName);
      arguments.addAll(refspecs);
    }
    return new PushResult(GitCommandLine.git(arguments), GitCommandLine.url(url), updates);
  }

  private String fullRefspec(String refspec) {
    if (refspec.startsWith("+")) {
      return "+" + fullRefspec(refspec.substring(1));
    }
    int colon = refspec.indexOf(':');
    if (colon < 0 && refspec.equals("HEAD")) {
      return "HEAD:" + git.currentBranch("push");
    }
    if (colon < 0) {
      String name = fullName(refspec);
      return name + ":" + name;
    }
    return fullName(refspec.substring(0, colon)) + ":" + fullName(refspec.substring(colon + 1));
  }

  private static String fullName(String name) {
    return name.isEmpty() || name.equals("HEAD") || name.startsWith("refs/") ? name : "refs/heads/" + name;
  }
}
