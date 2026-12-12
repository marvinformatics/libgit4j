package com.marvinformatics.libgit4j;

/**
 * A commit's signature and the bytes it signs, as {@link Repository#extractSignature} reads them
 * (git2-rs {@code Repository::extract_signature}). Verify them with the signer's tool, such as
 * {@code ssh-keygen -Y verify} or {@code gpg --verify}.
 *
 * @param signature the armored signature from the commit's signature header
 * @param signedData the commit object without its signature headers, byte for byte
 */
public record CommitSignature(String signature, byte[] signedData) {}
