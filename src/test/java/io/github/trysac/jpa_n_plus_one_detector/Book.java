package io.github.trysac.jpa_n_plus_one_detector;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** Test entity. */
@Entity
@Table(name = "books")
public class Book {
  @Id Long id;
  String title;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "author_id")
  Author author;

  /** Required by JPA. */
  public Book() {}

  Book(long id, String title, Author author) {
    this.id = id;
    this.title = title;
    this.author = author;
  }
}
