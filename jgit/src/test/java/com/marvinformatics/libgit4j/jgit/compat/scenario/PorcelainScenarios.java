package com.marvinformatics.libgit4j.jgit.compat.scenario;

import static com.marvinformatics.libgit4j.jgit.compat.scenario.Observe.attempt;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.errors.ConfigInvalidException;
import org.eclipse.jgit.lib.Config;
import org.eclipse.jgit.lib.ConfigConstants;
import org.eclipse.jgit.lib.ObjectId;
import org.eclipse.jgit.lib.Ref;
import org.eclipse.jgit.lib.StoredConfig;
import org.eclipse.jgit.storage.file.FileBasedConfig;
import org.eclipse.jgit.submodule.SubmoduleStatus;
import org.eclipse.jgit.transport.CredentialsProvider;
import org.eclipse.jgit.transport.RefSpec;
import org.eclipse.jgit.transport.TagOpt;
import org.eclipse.jgit.transport.URIish;
import org.eclipse.jgit.transport.UsernamePasswordCredentialsProvider;
import org.eclipse.jgit.util.FS;
import org.eclipse.jgit.util.SystemReader;

public final class PorcelainScenarios {

  private static final int TIMEOUT_SECONDS = 120;

  private PorcelainScenarios() {}

  public static Map<String, Object> shallowFetchCommit(String url, String dir, String commit) throws Exception {
    Map<String, Object> observed = new LinkedHashMap<>();
    observed.put("isId", ObjectId.isId(commit));
    try (Git git = Git.init().setDirectory(new File(dir)).call()) {
      git.remoteAdd().setName("origin").setUri(new URIish(url)).call();
      git.fetch()
          .setRemote("origin")
          .setRefSpecs(new RefSpec(commit))
          .setDepth(1)
          .setTagOpt(TagOpt.NO_TAGS)
          .setCredentialsProvider(credentials())
          .setTimeout(TIMEOUT_SECONDS)
          .call();
      observed.put("checkout", refName(git.checkout().setName(commit).call()));
    }
    return observed;
  }

  public static Map<String, Object> fullCloneCheckout(String url, String dir, String revision) throws Exception {
    Map<String, Object> observed = new LinkedHashMap<>();
    try (Git git =
        Git.cloneRepository()
            .setURI(url)
            .setDirectory(new File(dir))
            .setCredentialsProvider(credentials())
            .setCloneSubmodules(false)
            .setTimeout(TIMEOUT_SECONDS)
            .call()) {
      observed.put("checkout", attempt(() -> refName(git.checkout().setName(revision).call())));
    }
    return observed;
  }

  public static Map<String, Object> populateSubmodules(String dir) throws Exception {
    Map<String, Object> observed = new LinkedHashMap<>();
    try (Git git = Git.open(new File(dir))) {
      observed.put("init", sorted(git.submoduleInit().call()));
      StoredConfig config = git.getRepository().getConfig();
      List<String> subsections = new ArrayList<>(config.getSubsections("submodule"));
      observed.put("subsections", subsections);
      for (String name : subsections) {
        observed.put("url." + name, config.getString("submodule", name, "url"));
      }
      config.setString("libgit4j-test", null, "marker", "saved");
      config.save();
      observed.put("update", sorted(git.submoduleUpdate().setCredentialsProvider(credentials()).setTimeout(TIMEOUT_SECONDS).call()));
      Map<String, String> status = new TreeMap<>();
      for (Map.Entry<String, SubmoduleStatus> entry : git.submoduleStatus().call().entrySet()) {
        SubmoduleStatus submodule = entry.getValue();
        String head = submodule.getHeadId() != null ? submodule.getHeadId().abbreviate(7).name() : "(none)";
        status.put(entry.getKey(), submodule.getPath() + " " + head + " [" + submodule.getType() + "]");
      }
      observed.put("status", status);
    }
    return observed;
  }

  public static Map<String, Object> fetchAutoGcDisabledThroughSystemReader(String dir) throws Exception {
    SystemReader previous = SystemReader.getInstance();
    SystemReader.setInstance(new WithoutFetchAutoGc(previous));
    try (Git git = Git.open(new File(dir))) {
      Map<String, Object> observed = new LinkedHashMap<>();
      observed.put("autoGc", git.getRepository().getConfig().getBoolean("fetch", null, "autoGC", true));
      return observed;
    } finally {
      SystemReader.setInstance(previous);
    }
  }

  private static CredentialsProvider credentials() {
    return new UsernamePasswordCredentialsProvider("x-access-token", "unused-token");
  }

  private static String refName(Ref ref) {
    return ref == null ? "(detached)" : ref.getName();
  }

  private static List<String> sorted(Collection<String> values) {
    return values.stream().sorted().toList();
  }

  private static final class WithoutFetchAutoGc extends SystemReader.Delegate {

    WithoutFetchAutoGc(SystemReader delegate) {
      super(delegate);
    }

    @Override
    public FileBasedConfig openUserConfig(Config parent, FS fs) {
      FileBasedConfig userConfig = super.openUserConfig(parent, fs);
      return new FileBasedConfig(parent, userConfig.getFile(), fs) {
        @Override
        public void load() throws IOException, ConfigInvalidException {
          super.load();
          setBoolean(ConfigConstants.CONFIG_FETCH_SECTION, null, ConfigConstants.CONFIG_KEY_AUTOGC, false);
        }
      };
    }
  }
}
