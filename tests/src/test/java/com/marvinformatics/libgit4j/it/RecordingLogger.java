package com.marvinformatics.libgit4j.it;

import com.marvinformatics.libgit4j.GitException;
import com.marvinformatics.libgit4j.Logger;
import com.marvinformatics.libgit4j.Operation;
import com.marvinformatics.libgit4j.TransferProgress;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/** A {@link Logger} that keeps every line and structured event, so tests can assert on what was reported. */
final class RecordingLogger extends Logger {

  final List<String> lines = new ArrayList<>();
  final List<Operation> startedOperations = new ArrayList<>();
  final List<Operation> endedOperations = new ArrayList<>();
  final List<GitException> retriedErrors = new ArrayList<>();
  final List<GitException> errors = new ArrayList<>();
  final List<String> remoteMessages = new ArrayList<>();
  final List<TransferProgress> transferProgressReports = new ArrayList<>();
  final List<String> credentialUsernames = new ArrayList<>();

  @Override
  protected void log(Operation operation, String format, Object... args) {
    lines.add(String.format(format, args));
  }

  @Override
  protected void logStart(Operation operation) {
    startedOperations.add(operation);
    super.logStart(operation);
  }

  @Override
  protected void logSuccess(Operation operation, Duration elapsed) {
    endedOperations.add(operation);
    super.logSuccess(operation, elapsed);
  }

  @Override
  protected void logRetry(Operation operation, GitException error, int nextAttempt) {
    retriedErrors.add(error);
    super.logRetry(operation, error, nextAttempt);
  }

  @Override
  protected void logFatalError(Operation operation, GitException error, Duration elapsed) {
    errors.add(error);
    super.logFatalError(operation, error, elapsed);
  }

  @Override
  protected void logRemoteMessage(Operation operation, String message) {
    remoteMessages.add(message);
    super.logRemoteMessage(operation, message);
  }

  @Override
  protected void logTransferProgress(Operation operation, TransferProgress progress) {
    transferProgressReports.add(progress);
    super.logTransferProgress(operation, progress);
  }

  @Override
  protected void logCredentialRequest(
      Operation operation, String url, String username, int credentialAttempt) {
    credentialUsernames.add(username);
    super.logCredentialRequest(operation, url, username, credentialAttempt);
  }
}
