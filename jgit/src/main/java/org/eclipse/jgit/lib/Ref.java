package org.eclipse.jgit.lib;

public interface Ref {

  String getName();

  boolean isSymbolic();

  ObjectId getObjectId();
}
