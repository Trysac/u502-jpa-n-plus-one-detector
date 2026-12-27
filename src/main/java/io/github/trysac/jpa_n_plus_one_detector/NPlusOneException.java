package io.github.trysac.jpa_n_plus_one_detector;

/** Base error of this library, carrying a stable machine-readable code. */
public class NPlusOneException extends IllegalArgumentException {

  private static final long serialVersionUID = 1L;

  private final String code;

  /**
   * Creates the error.
   *
   * @param code the stable machine-readable code
   * @param message the human-readable message, never containing input text
   */
  public NPlusOneException(String code, String message) {
    super(message);
    this.code = code;
  }

  /**
   * Returns the machine-readable code.
   *
   * @return the code
   */
  public String code() {
    return code;
  }
}
