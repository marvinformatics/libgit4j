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
      boolean toUpstreamRemote = git.hasUpstream(branch)
          && (remoteName == null || remoteName.equals(git.upstreamRemote(branch)));
      if (toUpstreamRemote) {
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
      destination.push(forced, network().recordingPushUpdates(updates));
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
    return new PushResult(GitCommandLine.git(arguments), Urls.redact(url), updates);
  }

  private FetchOptions network() {
    if (options.fetchOptions() == null) {
      return git.fetchOptions();
    }
    if (git.fetchOptions().usesCredentialHelper()) {
      return options.fetchOptions().withCredentialHelper(git.fetchOptions().credentialHelperConfigs());
    }
    return options.fetchOptions();
  }

  private String fullRefspec(String refspec) {
    if (refspec.startsWith("+")) {
      return "+" + fullRefspec(refspec.substring(1));
    }
    int colon = refspec.indexOf(':');
    if (colon < 0 && refspec.equals("HEAD")) {
      return "HEAD:" + git.currentBranch("push");
    }
    String source = colon < 0 ? refspec : refspec.substring(0, colon);
    String fullSource = source.isEmpty() || source.equals("HEAD") ? source : referenceNamed(source);
    if (colon < 0) {
      return fullSource + ":" + fullSource;
    }
    return fullSource + ":" + fullDestination(refspec.substring(colon + 1), fullSource);
  }

  private String referenceNamed(String source) {
    try (Reference reference = git.repo().resolveReferenceFromShortName(source)) {
      return reference.name();
    } catch (GitException notAReference) {
      if (notAReference.code() != ErrorCode.NOT_FOUND && notAReference.code() != ErrorCode.INVALID_SPEC) {
        throw notAReference;
      }
      throw Git.error(
          ErrorCode.INVALID,
          ErrorClass.REFERENCE,
          "src refspec '" + source + "' does not match any branch, tag or other reference; push takes"
              + " reference names, not commit ids or revision expressions");
    }
  }

  private static String fullDestination(String destination, String source) {
    if (destination.isEmpty() || destination.equals("HEAD") || destination.startsWith("refs/")) {
      return destination;
    }
    if (source.startsWith("refs/tags/")) {
      return "refs/tags/" + destination;
    }
    if (source.isEmpty() || source.equals("HEAD") || source.startsWith("refs/heads/")) {
      return "refs/heads/" + destination;
    }
    throw Git.error(
        ErrorCode.INVALID,
        ErrorClass.REFERENCE,
        "The destination you provided is not a full refname (i.e., starting with \"refs/\"): '" + destination
            + "' for the source '" + source + "'");
  }
}
