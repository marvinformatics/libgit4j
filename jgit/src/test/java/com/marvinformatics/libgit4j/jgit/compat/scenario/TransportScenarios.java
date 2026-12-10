package com.marvinformatics.libgit4j.jgit.compat.scenario;

import static com.marvinformatics.libgit4j.jgit.compat.scenario.Observe.attempt;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.eclipse.jgit.transport.CredentialItem;
import org.eclipse.jgit.transport.RefSpec;
import org.eclipse.jgit.transport.TagOpt;
import org.eclipse.jgit.transport.URIish;
import org.eclipse.jgit.transport.UsernamePasswordCredentialsProvider;

public final class TransportScenarios {

  private TransportScenarios() {}

  public static Object uri(String input) {
    Object parsed = attempt(() -> new URIish(input));
    if (!(parsed instanceof URIish uri)) {
      return parsed;
    }
    Map<String, Object> observed = new LinkedHashMap<>();
    observed.put("scheme", String.valueOf(uri.getScheme()));
    observed.put("user", String.valueOf(uri.getUser()));
    observed.put("pass", String.valueOf(uri.getPass()));
    observed.put("host", String.valueOf(uri.getHost()));
    observed.put("port", uri.getPort());
    observed.put("path", String.valueOf(uri.getPath()));
    observed.put("rawPath", String.valueOf(uri.getRawPath()));
    observed.put("remote", uri.isRemote());
    observed.put("toString", uri.toString());
    observed.put("toPrivateString", uri.toPrivateString());
    observed.put("humanish", attempt(uri::getHumanishName));
    observed.put("equalsReparsed", attempt(() -> uri.equals(new URIish(input)) && uri.hashCode() == new URIish(input).hashCode()));
    observed.put("withoutPass", uri.setPass(null).toPrivateString());
    return observed;
  }

  public static Object refSpec(String input) {
    Object parsed = attempt(() -> new RefSpec(input));
    if (!(parsed instanceof RefSpec spec)) {
      return parsed;
    }
    Map<String, Object> observed = new LinkedHashMap<>();
    observed.put("source", String.valueOf(spec.getSource()));
    observed.put("destination", String.valueOf(spec.getDestination()));
    observed.put("force", spec.isForceUpdate());
    observed.put("wildcard", spec.isWildcard());
    observed.put("negative", spec.isNegative());
    observed.put("matching", spec.isMatching());
    observed.put("toString", spec.toString());
    observed.put("equalsReparsed", spec.equals(new RefSpec(input)));
    observed.put("forced", spec.setForceUpdate(true).toString());
    return observed;
  }

  public static Map<String, Object> tagOpt() {
    Map<String, Object> observed = new LinkedHashMap<>();
    observed.put("values", Arrays.stream(TagOpt.values()).map(TagOpt::name).toList());
    observed.put("options", Arrays.stream(TagOpt.values()).map(TagOpt::option).toList());
    observed.put("fromNoTags", TagOpt.fromOption("--no-tags").name());
    observed.put("fromEmpty", TagOpt.fromOption("").name());
    observed.put("fromInvalid", attempt(() -> TagOpt.fromOption("--bogus")));
    return observed;
  }

  public static Map<String, Object> usernamePassword() throws Exception {
    UsernamePasswordCredentialsProvider provider =
        new UsernamePasswordCredentialsProvider("x-access-token", "secret");
    CredentialItem.Username username = new CredentialItem.Username();
    CredentialItem.Password password = new CredentialItem.Password();
    Map<String, Object> observed = new LinkedHashMap<>();
    observed.put("interactive", provider.isInteractive());
    observed.put("supports", provider.supports(username, password));
    observed.put("supportsYesNo", provider.supports(new CredentialItem.YesNoType("Continue?")));
    URIish uri = new URIish("https://github.com/foo/bar.git");
    observed.put("get", provider.get(uri, List.of(username, password)));
    observed.put("username", username.getValue());
    observed.put("password", new String(password.getValue()));
    observed.put("prompts", username.getPromptText() + "/" + password.getPromptText());
    observed.put("secure", username.isValueSecure() + "/" + password.isValueSecure());
    observed.put("unsupported", attempt(() -> provider.get(uri, new CredentialItem.YesNoType("Continue?"))));
    provider.clear();
    observed.put("afterClear", attempt(() -> provider.get(uri, new CredentialItem.Username())));
    return observed;
  }
}
