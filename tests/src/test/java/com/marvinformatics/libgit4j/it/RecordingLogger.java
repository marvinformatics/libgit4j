package com.marvinformatics.libgit4j.it;

import com.marvinformatics.libgit4j.GitException;
import com.marvinformatics.libgit4j.Logger;
import com.marvinformatics.libgit4j.Operation;
import com.marvinformatics.libgit4j.TransferProgress;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

final class RecordingLogger extends Logger {

  final List<String> lines = new ArrayList<>();
  final List<Operation> started = new ArrayList<>();
  final List<Operation> ended = new ArrayList<>();
  final List<GitException> retries = new ArrayList<>();
  final List<GitException> errors = new ArrayList<>();
  final List<String> remoteMessages = new ArrayList<>();
  final List<TransferProgress> transfers = new ArrayList<>();
  final List<String> credentialUsers = new ArrayList<>();

  @Override
  protected void log(Operation operation, String format, Object... args) {
    lines.add(String.format(format, args));
  }

  @Override
  protected void logStart(Operation operation) {
    started.add(operation);
    super.logStart(operation);
  }

  @Override
  protected void logEnd(Operation operation, Duration elapsed) {
    ended.add(operation);
    super.logEnd(operation, elapsed);
  }

  @Override
  protected void logRetry(Operation operation, GitException error, int nextAttempt) {
    retries.add(error);
    super.logRetry(operation, error, nextAttempt);
  }

  @Override
  protected void logError(Operation operation, GitException error, Duration elapsed) {
    errors.add(error);
    super.logError(operation, error, elapsed);
  }

  @Override
  protected void logRemoteMessage(Operation operation, String message) {
    remoteMessages.add(message);
    super.logRemoteMessage(operation, message);
  }

  @Override
  protected void logTransferProgress(Operation operation, TransferProgress progress) {
    transfers.add(progress);
    super.logTransferProgress(operation, progress);
  }

  @Override
  protected void logCredentials(Operation operation, String url, String username, int attempt) {
    credentialUsers.add(username);
    super.logCredentials(operation, url, username, attempt);
  }
}
