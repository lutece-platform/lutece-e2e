package fr.paris.lutece.e2e.tests.macro.data;

import java.util.ArrayList;
import java.util.List;

/**
 * Valeurs attendues d'une reponse a un groupe repetable, iteration par iteration.
 *
 * <p>{@code questions} : titres exacts des questions du groupe, dans leur ordre de rangement. {@code iterations} : une
 * liste de valeurs par iteration soumise, dans l'ordre de {@code questions} ; une chaine vide est une valeur non
 * renseignee. Le nombre d'iterations est exact : une iteration de plus dans la reponse est un ecart.</p>
 */
public record IteratedResponseDataSet(List<String> questions, List<List<String>> iterations) {

    public IteratedResponseDataSet {
        if (questions == null || questions.isEmpty() || iterations == null || iterations.isEmpty()) {
            throw new IllegalArgumentException("Questions et au moins une iteration attendues");
        }
        questions = List.copyOf(questions);
        List<List<String>> copy = new ArrayList<>();
        for (List<String> values : iterations) {
            if (values.size() != questions.size()) {
                throw new IllegalArgumentException("Une valeur par question attendue dans chaque iteration : " + values);
            }
            copy.add(List.copyOf(values));
        }
        iterations = List.copyOf(copy);
    }

    /** Une iteration par personne, dans l'ordre donne. */
    public static IteratedResponseDataSet of(PersonDataSet... persons) {
        List<List<String>> values = new ArrayList<>();
        for (PersonDataSet person : persons) {
            values.add(person.values());
        }
        return new IteratedResponseDataSet(PersonDataSet.QUESTIONS, values);
    }

    /** Martin Charlie, Durand (prenom non renseigne), Petit Léa (date non renseignee) : trois iterations. */
    public static IteratedResponseDataSet defaults() {
        return of(PersonDataSet.martinCharlie(), PersonDataSet.durandSansPrenom(), PersonDataSet.petitLeaSansDate());
    }

    public int count() {
        return iterations.size();
    }
}
