package org.eclipse.jgit.internal.libgit4j;

import org.eclipse.jgit.lib.ObjectId;
import org.eclipse.jgit.submodule.SubmoduleStatusType;

public record SubmoduleState(
    SubmoduleStatusType type, String path, ObjectId indexId, ObjectId headId) {}
