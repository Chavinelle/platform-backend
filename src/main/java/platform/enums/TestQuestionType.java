package platform.enums;

/** QCM (corrigés automatiquement), question ouverte et exercice de code (corrigés par le recruteur). */
public enum TestQuestionType {
    QCM_UNIQUE, QCM_MULTIPLE, TEXTE, CODE;

    public boolean isChoice() {
        return this == QCM_UNIQUE || this == QCM_MULTIPLE;
    }
}
