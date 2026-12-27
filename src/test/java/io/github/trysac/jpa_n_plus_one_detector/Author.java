package io.github.trysac.jpa_n_plus_one_detector;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import java.util.ArrayList;
import java.util.List;

/** Test entity. */
@Entity
@Table(name = "authors")
public class Author {
  @Id Long id;
  String name;

  @OneToMany(mappedBy = "author")
  List<Book> books = new ArrayList<>();

  /** Required by JPA. */
  public Author() {}

  Author(long id, String name) {
    this.id = id;
    this.name = name;
  }
}
