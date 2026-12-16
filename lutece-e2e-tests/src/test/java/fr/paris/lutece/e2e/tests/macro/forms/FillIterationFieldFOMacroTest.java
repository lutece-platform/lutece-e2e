package fr.paris.lutece.e2e.tests.macro.forms;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import fr.paris.lutece.e2e.tests.macro.FormsContext;
import fr.paris.lutece.e2e.tests.macro.FormsNonRegSupport;
import fr.paris.lutece.e2e.tests.macro.MacroSupport;
import fr.paris.lutece.e2e.tests.macro.MacroTest;
import fr.paris.lutece.e2e.tests.suites.SkipIsFailureExtension;
import fr.paris.lutece.e2e.tests.macro.data.DossierDataSet;
import fr.paris.lutece.e2e.tests.macro.data.IterationFieldDataSet;
import fr.paris.lutece.e2e.tests.macro.data.PersonDataSet;
import io.qameta.allure.Allure;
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

import java.util.List;

/**
 * Brique macro FO : renseigner une question d'un groupe repetable dans une iteration donnee.
 *
 * <p>Champ vise par son id, jamais par son libelle : chaque iteration repete le meme libelle, et
 * {@code FillFieldFO} ne sait viser que la premiere. Texte : {@code #nIt<k>_attribute<idQuestion>}. Date : champ visible
 * {@code #nIt<k>_attribute<id>} (sans {@code name}, {@code input.lutece-datepicker}) ou l'on tape les chiffres comme
 * l'usager ({@code 12011990}) ; le script {@code initDateTyping} les met en forme et le calendrier alimente le champ
 * cache soumis {@code #nIt<k>_attribute<id>_hidden} ({@code name=nIt<k>_attribute<id>}) (releve du 2026-12-07). Case a
 * cocher : la case de l'iteration dont le libelle vaut la valeur du jeu (releve du 2026-12-08) ; une case a laisser
 * decochee n'est pas un jeu de saisie (rien n'est poste pour elle).</p>
 *
 * <p>Effet prouve sur le champ soumis : la valeur relue du champ texte, ou pour une date, le champ visible
 * ({@code jj/mm/aaaa}) <b>et</b> le champ cache ({@code aaaa-m-j 00:00:00}), qui est le seul envoye au serveur : un
 * champ visible rempli et un champ cache vide donnent une reponse vide. Le champ doit appartenir exactement au
 * {@code fieldset#fieldset-group_<groupId>_<k>} du groupe du jeu ({@code ctx.groups[groupIndex].groupId}) et de
 * l'iteration visee ; une question hors groupe ({@link IterationFieldDataSet#outsideGroup}) est
 * {@code nIt0_attribute<id>} et ne doit appartenir a aucun groupe. La persistance est prouvee plus loin par
 * {@code VerifyIteratedResponseValues}. Les iterations doivent avoir ete ajoutees avant : un ajout recharge le
 * formulaire et efface les saisies non postees.</p>
 *
 * <p>Lit : ids et types de {@code ctx.questions}, {@code ctx.groups[].groupId} ; page FO courante. Ecrit : rien.</p>
 */
@Epic("Forms")
@Feature("Front Office")
@Story("Renseigner une question d'une iteration")
@Tag("macro")
@Tag("forms")
@Tag("brick")
// Un saut d'une brique amont (Publish, OpenFormFO, ValidateSummary gardent des Assumptions) est un echec du standalone.
@ExtendWith(SkipIsFailureExtension.class)
public class FillIterationFieldFOMacroTest extends MacroTest {

    @Step("Renseigner '{data.question}' dans l'iteration {data.iteration}")
    public static void run(@Param(excluded = true, mode = Parameter.Mode.HIDDEN) FormsContext ctx, IterationFieldDataSet data) {
        // Libelle exact de l'etape : une question hors groupe n'a pas d'iteration.
        String label = data.groupIndex() == IterationFieldDataSet.OUTSIDE_GROUP
            ? "Renseigner '" + data.question() + "' (hors groupe)"
            : "Renseigner '" + data.question() + "' dans l'iteration " + data.iteration();
        Allure.getLifecycle().updateStep(step -> step.setName(label));

        int questionId = SetQuestionsExportableMacroTest.questionId(ctx, data.question());
        FormsContext.QuestionRef question = ctx.questions.stream().filter(q -> q.id == questionId).findFirst().orElseThrow();
        int k = data.iteration() - 1;
        String id = "nIt" + k + "_attribute" + questionId;
        Page page = ctx.page;
        Locator field = "CHECKBOX".equals(question.type) ? checkbox(ctx, id, data.value())
            : page.locator("form#form-validate [id='" + id + "']");
        MacroSupport.exigerVisible(field, "Le champ de '" + data.question() + "' doit etre affiche dans l'iteration "
            + data.iteration() + " (" + id + ", url " + page.url() + ")");
        String fieldset = (String) field.evaluate("e => (e.closest(\"fieldset[id^='fieldset-group_']\") || {}).id || ''");
        if (data.groupIndex() == IterationFieldDataSet.OUTSIDE_GROUP) {
            Assertions.assertEquals("", fieldset, "Le champ " + id + " ne doit appartenir a aucun groupe");
        } else {
            FormsContext.GroupRef group = ctx.groups.get(data.groupIndex());
            Assertions.assertTrue(group.groupId > 0, "L'id technique du groupe '" + group.title + "' doit etre resolu (CreateGroup)");
            Assertions.assertEquals("fieldset-group_" + group.groupId + "_" + k, fieldset,
                "Le champ " + id + " doit appartenir a l'iteration " + data.iteration() + " du groupe '" + group.title + "'");
        }

        if ("DATE".equals(question.type)) {
            Locator hidden = page.locator("form#form-validate input[type='hidden'][id='" + id + "_hidden'][name='" + id + "']");
            Assertions.assertEquals(1, hidden.count(), "Champ cache soumis de la date " + id + " attendu");
            field.click();
            field.fill("");
            field.pressSequentially(data.value().replaceAll("[^0-9]", ""));
        } else if ("CHECKBOX".equals(question.type)) {
            field.check();
        } else {
            field.fill(data.value());
        }
        verifyField(ctx, data);
    }

    /**
     * Case du choix {@code choice} d'une question a cases a cocher dans une iteration : {@code input[type=checkbox]} de
     * nom {@code nIt<k>_attribute<id>} (valeur = id du choix, id {@code nIt<k>_attribute<id>_<idChoix>}) dont le libelle
     * vaut exactement {@code choice} (releve du 2026-12-08). Exactement une case attendue.
     */
    static Locator checkbox(FormsContext ctx, String name, String choice) {
        @SuppressWarnings("unchecked")
        List<String> ids = (List<String>) ctx.page.locator("form#form-validate input[type='checkbox'][name='" + name + "']").evaluateAll(
            "(els, c) => els.filter(e => e.labels && e.labels.length > 0 && e.labels[0].innerText.trim() === c).map(e => e.id)", choice);
        Assertions.assertEquals(1, ids.size(), "Une seule case '" + choice + "' attendue pour " + name + " : " + ids);
        return ctx.page.locator("form#form-validate [id='" + ids.get(0) + "']");
    }

    /** Libelles des cases cochees d'une question a cases a cocher dans une iteration. */
    @SuppressWarnings("unchecked")
    static List<String> checkedChoices(FormsContext ctx, String name) {
        return (List<String>) ctx.page.locator("form#form-validate input[type='checkbox'][name='" + name + "']").evaluateAll(
            "els => els.filter(e => e.checked).map(e => (e.labels && e.labels.length > 0) ? e.labels[0].innerText.trim() : e.value)");
    }

    /**
     * Exige la valeur du jeu dans le champ de l'iteration visee : champ texte ; pour une date le champ visible
     * ({@code jj/mm/aaaa}) et le champ cache soumis ({@code aaaa-m-j 00:00:00}) ; pour des cases a cocher, exactement la
     * case du jeu cochee.
     */
    public static void verifyField(FormsContext ctx, IterationFieldDataSet data) {
        int questionId = SetQuestionsExportableMacroTest.questionId(ctx, data.question());
        FormsContext.QuestionRef question = ctx.questions.stream().filter(q -> q.id == questionId).findFirst().orElseThrow();
        String id = "nIt" + (data.iteration() - 1) + "_attribute" + questionId;
        String where = "'" + data.question() + "', iteration " + data.iteration();
        if ("CHECKBOX".equals(question.type)) {
            Assertions.assertEquals(List.of(data.value()), checkedChoices(ctx, id), "Cases cochees de " + where);
            return;
        }
        Locator field = ctx.page.locator("form#form-validate [id='" + id + "']");
        Locator hidden = ctx.page.locator("form#form-validate input[type='hidden'][id='" + id + "_hidden'][name='" + id + "']");
        Assertions.assertEquals(data.value(), field.inputValue(), "Valeur affichee de " + where);
        if (hidden.count() > 0) {
            Assertions.assertEquals(submittedDate(data.value()), hidden.inputValue(), "Date soumise (champ cache) de " + where);
        }
    }

    /** Forme soumise d'une date {@code jj/mm/aaaa} par le calendrier du front office : {@code aaaa-m-j 00:00:00}. */
    static String submittedDate(String date) {
        String[] parts = date.split("/");
        return Integer.parseInt(parts[2]) + "-" + Integer.parseInt(parts[1]) + "-" + Integer.parseInt(parts[0]) + " 00:00:00";
    }

    @Test
    @DisplayName("FO : renseigner Nom et Date de la deuxieme iteration, puis Observations hors groupe")
    void standaloneFillIterationFieldFO() {
        FormsContext ctx = newLoggedInContext();
        try {
            IterationFormProvisioning.form(ctx, false);
            OpenFormFOMacroTest.run(ctx);
            PersonDataSet camille = PersonDataSet.durandCamille();
            run(ctx, camille.fields(2).get(0));
            run(ctx, camille.fields(2).get(2));
            run(ctx, IterationFieldDataSet.outsideGroup(DossierDataSet.OBSERVATIONS, "Deux personnes"));
            Assertions.assertEquals("", ctx.page.locator("[id='nIt0_attribute"
                    + SetQuestionsExportableMacroTest.questionId(ctx, PersonDataSet.NOM) + "']").inputValue(),
                "La premiere iteration ne doit pas recevoir la saisie de la deuxieme");
        } finally {
            FormsNonRegSupport.cleanup(ctx);
        }
    }
}
