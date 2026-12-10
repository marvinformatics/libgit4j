package com.marvinformatics.libgit4j.jgit.compat.scenario;

import static com.marvinformatics.libgit4j.jgit.compat.scenario.Observe.attempt;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.eclipse.jgit.lib.Config;
import org.eclipse.jgit.lib.ConfigConstants;

public final class ConfigScenarios {

  private ConfigScenarios() {}

  public static Map<String, Object> submoduleUrlRewrite() {
    Config config = new Config();
    config.setString("submodule", "ssh-lib", "url", "git@github.com:foo/ssh.git");
    config.setString("submodule", "https-lib", "url", "https://github.com/foo/https.git");
    config.setString("submodule", "ssh-lib", "branch", "main");
    config.setString("submodule", "ssh-lib", "path", "vendor/lib");
    config.setString("core", null, "bare", "false");
    config.setString("submodule", "ssh-lib", "url", "https://github.com/foo/ssh.git");

    Map<String, Object> observed = new LinkedHashMap<>();
    observed.put("subsections", new ArrayList<>(config.getSubsections("submodule")));
    observed.put("subsectionsUpper", new ArrayList<>(config.getSubsections("SUBMODULE")));
    observed.put("sshUrl", config.getString("submodule", "ssh-lib", "url"));
    observed.put("httpsUrl", config.getString("submodule", "https-lib", "url"));
    observed.put("branch", config.getString("submodule", "ssh-lib", "branch"));
    observed.put("path", config.getString("submodule", "ssh-lib", "path"));
    observed.put("caseInsensitiveName", config.getString("Submodule", "ssh-lib", "URL"));
    observed.put("caseSensitiveSubsection", String.valueOf(config.getString("submodule", "SSH-LIB", "url")));
    observed.put("missing", String.valueOf(config.getString("submodule", "none", "url")));
    observed.put("sections", new ArrayList<>(config.getSections()));
    observed.put("names", new ArrayList<>(config.getNames("submodule", "ssh-lib")));
    observed.put("emptySubsections", new ArrayList<>(new Config().getSubsections("submodule")));
    return observed;
  }

  public static Map<String, Object> unsetAndSections() {
    Config config = new Config();
    config.setString("submodule", "a", "url", "https://a");
    config.setString("submodule", "b", "url", "https://b");
    config.unset("submodule", "a", "url");
    Map<String, Object> observed = new LinkedHashMap<>();
    observed.put("afterUnset", new ArrayList<>(config.getSubsections("submodule")));
    observed.put("unsetValue", String.valueOf(config.getString("submodule", "a", "url")));
    config.unsetSection("submodule", "b");
    observed.put("afterUnsetSection", new ArrayList<>(config.getSubsections("submodule")));
    config.setStringList("remote", "origin", "fetch", List.of("+refs/heads/*:refs/remotes/origin/*", "+refs/tags/*:refs/tags/*"));
    observed.put("stringList", Arrays.asList(config.getStringList("remote", "origin", "fetch")));
    observed.put("lastOfList", config.getString("remote", "origin", "fetch"));
    config.setString("remote", "origin", "fetch", "+refs/heads/main:refs/remotes/origin/main");
    observed.put("replacedList", Arrays.asList(config.getStringList("remote", "origin", "fetch")));
    return observed;
  }

  public static Map<String, Object> baseChain() {
    Config base = new Config();
    base.setString("submodule", "base-only", "url", "https://base");
    base.setString("submodule", "shared", "url", "https://base-shared");
    base.setString("user", null, "name", "Base");
    Config child = new Config(base);
    child.setString("submodule", "child-only", "url", "https://child");
    child.setString("submodule", "shared", "url", "https://child-shared");
    Map<String, Object> observed = new LinkedHashMap<>();
    observed.put("subsections", new ArrayList<>(child.getSubsections("submodule")));
    observed.put("shared", child.getString("submodule", "shared", "url"));
    observed.put("inherited", child.getString("user", null, "name"));
    observed.put("stringList", Arrays.asList(child.getStringList("submodule", "shared", "url")));
    observed.put("sections", new ArrayList<>(child.getSections()));
    observed.put("ownNames", new ArrayList<>(child.getNames("user")));
    observed.put("baseIdentity", child.getBaseConfig() == base);
    return observed;
  }

  public static Object booleanValue(String value) {
    Config config = new Config();
    if (value != null) {
      config.setString(ConfigConstants.CONFIG_FETCH_SECTION, null, ConfigConstants.CONFIG_KEY_AUTOGC, value);
    }
    return attempt(() -> config.getBoolean("fetch", null, "autoGC", true) + "/" + config.getBoolean("FETCH", "AUTOGC"));
  }

  public static Map<String, Object> setBoolean() {
    Config config = new Config();
    config.setBoolean(ConfigConstants.CONFIG_FETCH_SECTION, null, ConfigConstants.CONFIG_KEY_AUTOGC, false);
    Map<String, Object> observed = new LinkedHashMap<>();
    observed.put("raw", config.getString("fetch", null, "autogc"));
    observed.put("parsed", config.getBoolean("fetch", null, "autoGC", true));
    observed.put("sections", new ArrayList<>(config.getSections()));
    return observed;
  }

  public static Object intValue(String value) {
    Config config = new Config();
    config.setString("core", null, "n", value);
    return attempt(() -> config.getInt("core", "n", -1) + "/" + config.getLong("core", null, "n", -1L));
  }

  public static Map<String, Object> constants() {
    Map<String, Object> observed = new LinkedHashMap<>();
    observed.put("fetch", ConfigConstants.CONFIG_FETCH_SECTION);
    observed.put("autogc", ConfigConstants.CONFIG_KEY_AUTOGC);
    observed.put("submodule", ConfigConstants.CONFIG_SUBMODULE_SECTION);
    observed.put("url", ConfigConstants.CONFIG_KEY_URL);
    observed.put("path", ConfigConstants.CONFIG_KEY_PATH);
    observed.put("remote", ConfigConstants.CONFIG_REMOTE_SECTION);
    observed.put("core", ConfigConstants.CONFIG_CORE_SECTION);
    return observed;
  }
}
