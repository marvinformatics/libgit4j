package com.marvinformatics.libgit4j;

import java.util.List;
import java.util.Optional;

/**
 * What {@code git tag} created, deleted or listed.
 *
 * @param command such as {@code git tag -a -m Release v1.0}
 * @param tags the tag created or deleted, or the tags listed, sorted by name
 * @param id the created tag's id, the tag object for an annotated tag, or the id the deleted tag
 *     pointed to; empty for a listing
 * @param deleted whether the tag was deleted
 */
public record TagResult(String command, List<String> tags, Optional<Oid> id, boolean deleted)
    implements GitResult {

  /** Copies {@code tags}. */
  public TagResult {
    tags = List.copyOf(tags);
  }

  /**
   * {@code Deleted tag 'v1.0' (was 1a2b3c4)} after a delete, a name per line after a listing, and
   * nothing after a create, as git prints them.
   */
  @Override
  public String output() {
    if (deleted) {
      return "Deleted tag '" + tags.getFirst() + "' (was " + GitCommandLine.shortId(id.orElseThrow()) + ")";
    }
    return id.isPresent() ? "" : String.join("\n", tags);
  }

  @Override
  public String toString() {
    return GitCommandLine.describe(this);
  }
}
