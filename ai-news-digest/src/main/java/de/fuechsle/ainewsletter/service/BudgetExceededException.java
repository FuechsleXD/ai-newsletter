package de.fuechsle.ainewsletter.service;

/** The monthly budget is reached; a manual run is not started (422, docs/05-api.md). */
public class BudgetExceededException extends RuntimeException {

  public BudgetExceededException() {
    super("Das Monatsbudget ist erreicht; neue Läufe starten erst im nächsten Monat");
  }
}
