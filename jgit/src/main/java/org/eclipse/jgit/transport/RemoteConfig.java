package org.eclipse.jgit.transport;

import java.io.Serializable;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.eclipse.jgit.lib.Config;

public class RemoteConfig implements Serializable {

  private static final long serialVersionUID = 1L;

  private final String name;

  private final List<URIish> uris = new ArrayList<>();

  private final List<RefSpec> fetch = new ArrayList<>();

  public RemoteConfig(Config rc, String remoteName) throws URISyntaxException {
    name = remoteName;
    for (String url : rc.getStringList("remote", name, "url")) {
      uris.add(new URIish(url));
    }
    for (String spec : rc.getStringList("remote", name, "fetch")) {
      fetch.add(new RefSpec(spec));
    }
  }

  public String getName() {
    return name;
  }

  public List<URIish> getURIs() {
    return Collections.unmodifiableList(uris);
  }

  public List<RefSpec> getFetchRefSpecs() {
    return Collections.unmodifiableList(fetch);
  }
}
