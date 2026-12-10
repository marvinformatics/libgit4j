package com.marvinformatics.libgit4j;

import java.util.Set;

@FunctionalInterface
public interface CredentialsCallback {

  Cred credentials(String url, String usernameFromUrl, Set<CredentialType> allowed);
}
