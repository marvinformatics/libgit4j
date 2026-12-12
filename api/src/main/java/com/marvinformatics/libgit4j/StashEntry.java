package com.marvinformatics.libgit4j;

/**
 * One saved stash, as {@code git stash list} shows it ({@code git_stash_cb}, git2-rs {@code
 * stash_foreach}).
 *
 * @param index its position, {@code 0} for the newest, as in {@code stash@{0}}
 * @param message such as {@code WIP on main: 1a2b3c4 subject} or {@code On main: <message>}
 * @param id the stash commit
 */
public record StashEntry(int index, String message, Oid id) {}
