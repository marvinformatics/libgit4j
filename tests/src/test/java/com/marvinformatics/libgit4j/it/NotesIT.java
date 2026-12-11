package com.marvinformatics.libgit4j.it;

import static com.marvinformatics.libgit4j.it.GitCli.git;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.marvinformatics.libgit4j.Config;
import com.marvinformatics.libgit4j.ErrorCode;
import com.marvinformatics.libgit4j.FileMode;
import com.marvinformatics.libgit4j.GitException;
import com.marvinformatics.libgit4j.InitOptions;
import com.marvinformatics.libgit4j.Note;
import com.marvinformatics.libgit4j.NoteEntry;
import com.marvinformatics.libgit4j.ObjectFormat;
import com.marvinformatics.libgit4j.Oid;
import com.marvinformatics.libgit4j.Repository;
import com.marvinformatics.libgit4j.Signature;
import com.marvinformatics.libgit4j.TreeBuilder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.Parameter;

/** Adds, reads, lists and removes notes, checking each against {@code git notes}. */
@BothFormats
class NotesIT {

  private static final Signature AUTHOR =
      new Signature("Author", "author@example.invalid", OffsetDateTime.parse("2026-01-02T03:04:05-03:00"));
  private static final Signature COMMITTER =
      new Signature("Committer", "committer@example.invalid", OffsetDateTime.parse("2026-01-03T03:04:05-03:00"));

  @TempDir Path directory;

  @Parameter ObjectFormat format;

  private Oid first;
  private Oid second;

  @BeforeEach
  void commitTwice() {
    try (Repository repository =
            Repository.init(directory, new InitOptions().bare(true).objectFormat(format).initialBranch("main"));
        TreeBuilder tree = repository.treeBuilder()) {
      tree.insert("file.txt", repository.blob("file\n".getBytes(StandardCharsets.UTF_8)), FileMode.BLOB);
      Oid root = tree.write();
      first = repository.commit("HEAD", AUTHOR, AUTHOR, "first", root, List.of());
      second = repository.commit("HEAD", AUTHOR, AUTHOR, "second", root, List.of(first));
    }
  }

  @Test
  void addsReadsAndListsNotesInTheDefaultRef() {
    try (Repository repository = Repository.open(directory)) {
      Oid note = repository.note(null, AUTHOR, COMMITTER, first, "reviewed\n", false);

      assertThat(repository.noteDefaultRef()).isEqualTo("refs/notes/commits");
      assertThat(repository.findNote(null, first)).contains(new Note(note, "reviewed\n", AUTHOR, COMMITTER));
      assertThat(repository.findNote(null, second)).isEmpty();
      assertThat(repository.notes(null)).containsExactly(new NoteEntry(note, first));
    }
    assertThat(git(directory, "notes", "show", first.toString())).isEqualTo("reviewed");
    assertThat(git(directory, "notes", "list")).isEqualTo(git(directory, "rev-parse", "refs/notes/commits:" + first) + " " + first);
  }

  @Test
  void refusesToOverwriteANoteUnlessForcedAndRemovesIt() {
    try (Repository repository = Repository.open(directory)) {
      repository.note("refs/notes/review", AUTHOR, COMMITTER, second, "first draft\n", false);

      assertThatThrownBy(() -> repository.note("refs/notes/review", AUTHOR, COMMITTER, second, "again\n", false))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.EXISTS));
      repository.note("refs/notes/review", AUTHOR, COMMITTER, second, "final\n", true);
      assertThat(repository.findNote("refs/notes/review", second)).map(Note::message).contains("final\n");
      assertThat(git(directory, "notes", "--ref", "review", "show", second.toString())).isEqualTo("final");

      repository.noteDelete("refs/notes/review", AUTHOR, COMMITTER, second);
      assertThat(repository.notes("refs/notes/review")).isEmpty();
      assertThatThrownBy(() -> repository.noteDelete("refs/notes/review", AUTHOR, COMMITTER, second))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));
    }
  }

  @Test
  void aMissingNotesRefHasNoNotesAndCoreNotesRefMovesTheDefault() {
    try (Repository repository = Repository.open(directory);
        Config config = repository.config()) {
      assertThat(repository.notes("refs/notes/none")).isEmpty();
      assertThat(repository.findNote("refs/notes/none", first)).isEmpty();

      config.set("core.notesRef", "refs/notes/custom");
      assertThat(repository.noteDefaultRef()).isEqualTo("refs/notes/custom");
    }
  }
}
