package com.marvinformatics.libgit4j;

import com.marvinformatics.libgit4j.build.CheckoutBuilder;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public final class Repository implements AutoCloseable {

  private Repository() {}

  public static Repository init(Path path) {
    throw CoreStub.missing("Repository.init(Path)");
  }

  public static Repository init(Path path, InitOptions options) {
    throw CoreStub.missing("Repository.init(Path, InitOptions)");
  }

  public static Repository open(Path path) {
    throw CoreStub.missing("Repository.open(Path)");
  }

  public Path path() {
    throw CoreStub.missing("Repository.path()");
  }

  public Optional<Path> workdir() {
    throw CoreStub.missing("Repository.workdir()");
  }

  public boolean isBare() {
    throw CoreStub.missing("Repository.isBare()");
  }

  public boolean isEmpty() {
    throw CoreStub.missing("Repository.isEmpty()");
  }

  public ObjectFormat objectFormat() {
    throw CoreStub.missing("Repository.objectFormat()");
  }

  public Config config() {
    throw CoreStub.missing("Repository.config()");
  }

  public Remote remote(String name, String url) {
    throw CoreStub.missing("Repository.remote(String, String)");
  }

  public Remote remoteAnonymous(String url) {
    throw CoreStub.missing("Repository.remoteAnonymous(String)");
  }

  public Remote findRemote(String name) {
    throw CoreStub.missing("Repository.findRemote(String)");
  }

  public GitObject revparseSingle(String spec) {
    throw CoreStub.missing("Repository.revparseSingle(String)");
  }

  public Reference findReference(String name) {
    throw CoreStub.missing("Repository.findReference(String)");
  }

  public void checkoutTree(GitObject treeish, CheckoutBuilder checkout) {
    throw CoreStub.missing("Repository.checkoutTree(GitObject, CheckoutBuilder)");
  }

  public void setHead(String refname) {
    throw CoreStub.missing("Repository.setHead(String)");
  }

  public void setHeadDetached(Oid commit) {
    throw CoreStub.missing("Repository.setHeadDetached(Oid)");
  }

  public List<Submodule> submodules() {
    throw CoreStub.missing("Repository.submodules()");
  }

  public Set<SubmoduleStatus> submoduleStatus(String name, SubmoduleIgnore ignore) {
    throw CoreStub.missing("Repository.submoduleStatus(String, SubmoduleIgnore)");
  }

  public Submodule submodule(String url, Path path, boolean useGitlink) {
    throw CoreStub.missing("Repository.submodule(String, Path, boolean)");
  }

  public Index index() {
    throw CoreStub.missing("Repository.index()");
  }

  public Signature signature() {
    throw CoreStub.missing("Repository.signature()");
  }

  public Tree findTree(Oid id) {
    throw CoreStub.missing("Repository.findTree(Oid)");
  }

  public Commit findCommit(Oid id) {
    throw CoreStub.missing("Repository.findCommit(Oid)");
  }

  public Oid commit(
      String updateRef,
      Signature author,
      Signature committer,
      String message,
      Tree tree,
      List<Commit> parents) {
    throw CoreStub.missing("Repository.commit(String, Signature, Signature, String, Tree, List)");
  }

  @Override
  public void close() {}
}
