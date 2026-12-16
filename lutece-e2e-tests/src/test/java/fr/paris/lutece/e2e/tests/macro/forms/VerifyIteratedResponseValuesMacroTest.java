package fr.paris.lutece.e2e.tests.macro.forms;

import fr.paris.lutece.e2e.tests.macro.Evidence;
import fr.paris.lutece.e2e.tests.macro.FormsContext;
import fr.paris.lutece.e2e.tests.macro.FormsNonRegSupport;
import fr.paris.lutece.e2e.tests.macro.MacroSupport;
import fr.paris.lutece.e2e.tests.macro.MacroTest;
import fr.paris.lutece.e2e.tests.suites.SkipIsFailureExtension;
import fr.paris.lutece.e2e.tests.macro.data.DossierDataSet;
import fr.paris.lutece.e2e.tests.macro.data.IteratedResponseDataSet;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Param;
import io.qameta.allure.Step;
import io.qameta.allure.Story;
import io.qameta.allure.model.Parameter;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Brique de verification : la derniere reponse porte, iteration par iteration, les valeurs saisies, relues dans son
 * detail BO.
 *
 * <p>Remplace {@code VerifyResponseValues} pour une reponse a un groupe repetable : celle-ci indexe les valeurs par
 * titre de question et echoue des qu'un titre se repete (« Question 'Nom' affichee deux fois », rejoue le 2026-12-07).
 * Ici chaque ligne du detail est identifiee par son attribut {@code data-display-control="<idQuestion>_<k>"} (k = index
 * d'iteration, a partir de 0) : titre en {@code > .row > .col-sm-3}, valeur en {@code > .row > .col-sm-9}. Chemin
 * reel : lien {@code data-url} de la ligne de la reponse dans la multivue.</p>
 *
 * <p>Effet prouve sur l'etat persiste : « Dossier » et « Observations » (hors groupe) en ligne {@code <id>_0}, et pour
 * chaque iteration et chaque question du groupe la ligne {@code <id>_<k>}, avec le titre de la question et la valeur
 * attendue (egalite stricte) ; une valeur attendue vide admet une ligne absente ou de valeur vide. Aucune autre ligne
 * de ces questions : une iteration en trop, ou une valeur rangee dans la mauvaise iteration, echoue a sa ligne.</p>
 *
 * <p>Lit : {@code ctx.lastResponseId} ({@code VerifyResponseRecorded}), ids de {@code ctx.questions}. Ecrit : rien.</p>
 */
@Epic("Forms")
@Feature("Reponses")
@Story("Verifier les valeurs d'une reponse iteree")
@Tag("macro")
@Tag("forms")
@Tag("brick")
// Un saut d'une brique amont (Publish, OpenFormFO, ValidateSummary gardent des Assumptions) est un echec du standalone.
@ExtendWith(SkipIsFailureExtension.class)
public class VerifyIteratedResponseValuesMacroTest extends MacroTest {

    private static final String ROWS_JS = "rows => rows.map(r => ({ key: r.getAttribute('data-display-control') || r.getAttribute('displaycontrol'),"
        + " title: ((r.querySelector(':scope > .row > .col-sm-3') || {}).innerText || '').replace(/\\s+/g, ' ').trim(),"
        + " value: ((r.querySelector(':scope > .row > .col-sm-9') || {}).innerText || '').replace(/\\s+/g, ' ').trim() }))";

    @Step("Verifier les valeurs du dossier '{data.dossier}' dans le detail BO de la derniere reponse")
    public static void run(@Param(excluded = true, mode = Parameter.Mode.HIDDEN) FormsContext ctx, DossierDataSet data) {
        Assertions.assertNotNull(ctx.lastResponseId, "Une reponse doit avoir ete retrouvee dans la multivue (VerifyResponseRecorded)");
        int responseId = ctx.lastResponseId;
        Map<String, Integer> ids = new LinkedHashMap<>();
        for (String question : DossierDataSet.QUESTIONS) {
            ids.put(question, SetQuestionsExportableMacroTest.questionId(ctx, question));
        }
        // Lignes attendues : cle <idQuestion>_<k> -> titre, valeur.
        Map<String, List<String>> expected = new LinkedHashMap<>();
        expected.put(ids.get(DossierDataSet.DOSSIER) + "_0", List.of(DossierDataSet.DOSSIER, data.dossier()));
        IteratedResponseDataSet persons = data.persons();
        for (int k = 0; k < persons.count(); k++) {
            for (int q = 0; q < persons.questions().size(); q++) {
                String title = persons.questions().get(q);
                expected.put(ids.get(title) + "_" + k, List.of(title, persons.iterations().get(k).get(q)));
            }
        }
        expected.put(ids.get(DossierDataSet.OBSERVATIONS) + "_0", List.of(DossierDataSet.OBSERVATIONS, data.observations()));

        FormsNonRegSupport.multiviewResponseIds(ctx);
        @SuppressWarnings("unchecked")
        List<String> urls = (List<String>) ctx.page.locator("[data-url*='view_form_response_details']")
            .evaluateAll("els => [...new Set(els.map(e => e.getAttribute('data-url')))]");
        String url = urls.stream().filter(u -> Integer.valueOf(responseId).equals(FormsNonRegSupport.intParam(u, "id_form_response")))
            .findFirst().orElse(null);
        Assertions.assertNotNull(url, "La multivue doit proposer le lien de detail de la reponse " + responseId);
        MacroSupport.navigate(ctx, "/" + url.replaceFirst("^/", ""));
        MacroSupport.exigerPresent(ctx.page.locator("#form-response-details #steps-content"),
            "Le detail de la reponse " + responseId + " doit etre affiche (url " + ctx.page.url() + ")");
        String heading = FormsNonRegSupport.responseDetailHeading(ctx);
        Assertions.assertTrue(Pattern.compile("n° " + responseId + "(?!\\d)").matcher(heading).find(),
            "Le titre du detail doit nommer la reponse " + responseId + " : " + heading);

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> rows = (List<Map<String, Object>>) ctx.page
            .locator("#steps-content li:is([displaycontrol], [data-display-control]):has(> .row > .col-sm-3)").evaluateAll(ROWS_JS);
        Map<String, Map<String, Object>> byKey = new LinkedHashMap<>();
        for (Map<String, Object> row : rows) {
            Assertions.assertNull(byKey.put((String) row.get("key"), row), "Ligne " + row.get("key") + " affichee deux fois : " + rows);
        }
        Evidence.texte("Detail de la reponse " + responseId, rows.toString());
        Evidence.capture(ctx.page, "Detail de la reponse iteree " + responseId);

        List<String> gaps = new ArrayList<>();
        for (Map.Entry<String, List<String>> entry : expected.entrySet()) {
            String key = entry.getKey();
            String title = entry.getValue().get(0);
            String value = entry.getValue().get(1);
            Map<String, Object> row = byKey.get(key);
            if (row == null) {
                if (!value.isEmpty()) {
                    gaps.add(key + " absente (attendu " + title + " = " + value + ")");
                }
            } else if (!title.equals(row.get("title")) || !value.equals(row.get("value"))) {
                gaps.add(key + " : " + row.get("title") + " = " + row.get("value") + " (attendu " + title + " = " + value + ")");
            }
        }
        for (String key : byKey.keySet()) {
            if (key != null && key.matches("\\d+_\\d+") && ids.containsValue(Integer.valueOf(key.split("_")[0]))
                && !expected.containsKey(key)) {
                gaps.add(key + " : ligne en trop (" + byKey.get(key).get("title") + " = " + byKey.get(key).get("value") + ")");
            }
        }
        Assertions.assertTrue(gaps.isEmpty(), "Ecarts du detail de la reponse " + responseId + " : " + gaps);
    }

    @Test
    @DisplayName("Dossier Martin (3 personnes), ajout de la case Allergie, dossier Bernard (2 personnes, case decochee puis cochee), relus dans le detail BO")
    void standaloneVerifyIteratedResponseValues() {
        FormsContext ctx = newLoggedInContext();
        try {
            IterationFormProvisioning.form(ctx, false);
            IterationFormProvisioning.submit(ctx, DossierDataSet.familleMartin());
            IterationFormProvisioning.addAllergie(ctx, false);
            run(ctx, DossierDataSet.familleMartin());
            IterationFormProvisioning.submit(ctx, DossierDataSet.familleBernard());
            run(ctx, DossierDataSet.familleBernard());
        } finally {
            FormsNonRegSupport.cleanup(ctx);
        }
    }
}
