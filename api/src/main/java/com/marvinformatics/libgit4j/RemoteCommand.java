package com.marvinformatics.libgit4j;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * {@code git remote}, from {@link Git#remote()}: set it up, then {@link #call()}. Without a mode it
 * lists the remotes, as {@code git remote -v} does.
 */
public final class RemoteCommand {

  private final Git git;
  private String name;
  private String url;
  private String newName;
  private boolean add;
  private boolean remove;
  private boolean rename;
  private boolean setUrl;
  private boolean push;

  RemoteCommand(Git git) {
    this.git = git;
  }

  /** {@code <name>} of the remote to add, remove, rename or change, such as {@code upstream}. */
  public RemoteCommand name(String name) {
    this.name = Objects.requireNonNull(name, "name");
    return this;
  }

  /** {@code <url>} for {@link #add()} or {@link #setUrl()}. */
  public RemoteCommand url(String url) {
    this.url = Objects.requireNonNull(url, "url");
    return this;
  }

  /** {@code <new>} for {@link #rename()}. */
  public RemoteCommand newName(String newName) {
    this.newName = Objects.requireNonNull(newName, "newName");
    return this;
  }

  /** {@code add}: adds the {@link #name} remote at {@link #url}. */
  public RemoteCommand add() {
    add = true;
    return this;
  }

  /** {@code remove}: removes the {@link #name} remote, its remote-tracking branches and settings. */
  public RemoteCommand remove() {
    remove = true;
    return this;
  }

  /** {@code rename}: renames the {@link #name} remote to {@link #newName}. */
  public RemoteCommand rename() {
    rename = true;
    return this;
  }

  /** {@code set-url}: sets the {@link #name} remote's URL to {@link #url}. */
  public RemoteCommand setUrl() {
    setUrl = true;
    return this;
  }

  /** {@code --push}, with {@link #setUrl()}: sets the URL pushes go to instead. */
  public RemoteCommand push() {
    push = true;
    return this;
  }

  /**
   * Lists, adds, removes, renames or changes the remotes.
   *
   * @throws GitException {@link ErrorCode#INVALID} if the settings contradict each other, such as two
   *     modes, a {@link #url} without {@link #add()} or {@link #setUrl()}, or a missing name or URL;
   *     {@link ErrorCode#EXISTS} if the remote to add, or the new name, exists; {@link
   *     ErrorCode#NOT_FOUND} if the remote to change does not exist; {@link ErrorCode#INVALID_SPEC}
   *     if a name is not valid; as {@link Repository#remoteRename} does for a rename
   */
  public RemoteResult call() {
    List<String> arguments = arguments();
    Repository repository = git.repo();
    List<String> kept = List.of();
    if (add) {
      repository.addRemote(name, url).close();
    } else if (remove) {
      repository.remoteDelete(name);
    } else if (rename) {
      kept = repository.remoteRename(name, newName);
    } else if (setUrl && push) {
      repository.remoteSetPushUrl(name, url);
    } else if (setUrl) {
      repository.remoteSetUrl(name, url);
    }
    boolean listed = !add && !remove && !rename && !setUrl;
    return new RemoteResult(GitCommandLine.git(arguments), remotes(repository), kept, listed);
  }

  private static List<RemoteResult.Entry> remotes(Repository repository) {
    List<RemoteResult.Entry> remotes = new ArrayList<>();
    for (String remote : repository.remotes()) {
      try (Remote found = repository.findRemote(remote)) {
        String pushUrl = found.pushUrl() == null ? found.url() : found.pushUrl();
        remotes.add(new RemoteResult.Entry(remote, Urls.redact(found.url()), Urls.redact(pushUrl)));
      }
    }
    return remotes;
  }

  private List<String> arguments() {
    long modes = List.of(add, remove, rename, setUrl).stream().filter(Boolean::booleanValue).count();
    if (modes > 1) {
      throw invalid("add, remove, rename and set-url are exclusive");
    }
    if (url != null && !add && !setUrl) {
      throw invalid("a URL only applies to add or set-url");
    }
    if (newName != null && !rename) {
      throw invalid("a new name only applies to rename");
    }
    if (push && !setUrl) {
      throw invalid("--push only applies to set-url");
    }
    if (modes == 0) {
      if (name != null) {
        throw invalid("listing takes no name");
      }
      return List.of("remote", "-v");
    }
    if (name == null || ((add || setUrl) && url == null) || (rename && newName == null)) {
      throw invalid("missing " + (name == null ? "the remote name" : rename ? "the new name" : "the URL"));
    }
    if (add) {
      return List.of("remote", "add", name, url);
    }
    if (remove) {
      return List.of("remote", "remove", name);
    }
    if (rename) {
      return List.of("remote", "rename", name, newName);
    }
    return push ? List.of("remote", "set-url", "--push", name, url) : List.of("remote", "set-url", name, url);
  }

  private static GitException invalid(String message) {
    return Git.error(ErrorCode.INVALID, ErrorClass.CONFIG, message);
  }
}
