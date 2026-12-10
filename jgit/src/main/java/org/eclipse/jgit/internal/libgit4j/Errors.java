package org.eclipse.jgit.internal.libgit4j;

import com.marvinformatics.libgit4j.ErrorCode;
import com.marvinformatics.libgit4j.GitException;
import java.util.EnumSet;
import java.util.Set;
import org.eclipse.jgit.api.errors.GitAPIException;
import org.eclipse.jgit.api.errors.InvalidRemoteException;
import org.eclipse.jgit.api.errors.JGitInternalException;
import org.eclipse.jgit.api.errors.TransportException;

final class Errors {

  private static final Set<ErrorCode> TRANSPORT_CODES =
      EnumSet.of(ErrorCode.AUTH, ErrorCode.CERTIFICATE, ErrorCode.EOF, ErrorCode.TIMEOUT);

  private Errors() {}

  static GitAPIException transfer(GitException e, String remote) {
    if (e.isNetwork() || TRANSPORT_CODES.contains(e.code())) {
      return new TransportException(remote + ": " + e.getMessage(), e);
    }
    if (e.code() == ErrorCode.NOT_FOUND) {
      return new InvalidRemoteException("Invalid remote: " + remote, e);
    }
    throw internal(e);
  }

  static JGitInternalException internal(GitException e) {
    return new JGitInternalException(e.getMessage(), e);
  }
}
