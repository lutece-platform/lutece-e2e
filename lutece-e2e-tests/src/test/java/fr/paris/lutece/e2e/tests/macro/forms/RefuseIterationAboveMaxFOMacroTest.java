package fr.paris.lutece.e2e.tests.macro.forms;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.options.WaitForSelectorState;
import fr.paris.lutece.e2e.tests.macro.Evidence;
import fr.paris.lutece.e2e.tests.macro.FormsContext;
import fr.paris.lutece.e2e.tests.macro.FormsNonRegSupport;
import fr.paris.lutece.e2e.tests.macro.MacroTest;
import fr.paris.lutece.e2e.tests.suites.SkipIsFailureExtension;
import fr.paris.lutece.e2e.tests.macro.data.IterationStateDataSet;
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
 * Brique negative FO : un groupe repetable arrive a son maximum n'accepte pas d'iteration de plus.
 *
 * <p>Regle lue dans le code, pas dans l'ecran : {@code CompositeGroupDisplay.isIterable}
 * ({@code CompositeGroupDisplay.java:380}) refuse l'ajout quand {@code iterationMax > 0 && iterationMax - 1 <=}
 * l'index de la derniere iteration, et {@code iterate} ({@code :406}) n'ajoute alors rien. Precondition exigee : le
 * groupe a un maximum non nul, et la page affiche exactement ce maximum d'iterations.</p>
 *
 * <p>Le refus est silencieux (aucun message rendu) : la brique asserte, sur le chemin reel, l'absence du bouton
 * d'ajout ({@link VerifyIterationsFOMacroTest}) et l'absence d'alerte. Puis, pour prouver que le <b>serveur</b> refuse
 * et pas seulement le gabarit, elle soumet le formulaire par un bouton {@code action_addIteration} injecte, identique a
 * celui que la page rend sous le maximum (valeur = id d'affichage du groupe), et relit l'etat : toujours le maximum.
 * <b>A calibrer (§4-bis.5)</b> : ce bouton n'existe pas sur la page, il est fabrique par le test, faute de chemin reel
 * vers le refus serveur ; l'effet est relu dans l'interface.</p>
 *
 * <p>Lit : {@code ctx.groups[]} (bornes relues par {@code CreateGroup}/{@code ModifyGroup}). Ecrit : rien.</p>
 */
@Epic("Forms")
@Feature("Front Office")
@Story("Refuser une iteration au-dela du maximum")
@Tag("macro")
@Tag("forms")
@Tag("brick")
// Un saut d'une brique amont (Publish, OpenFormFO, ValidateSummary gardent des Assumptions) est un echec du standalone.
@ExtendWith(SkipIsFailureExtension.class)
public class RefuseIterationAboveMaxFOMacroTest extends MacroTest {

    @Step("Refuser une iteration au-dela du maximum du groupe {data.groupIndex}")
    public static void run(@Param(excluded = true, mode = Parameter.Mode.HIDDEN) FormsContext ctx, IterationStateDataSet data) {
        FormsContext.GroupRef group = ctx.groups.get(data.groupIndex());
        Assertions.assertTrue(group.iterationMax > 0 && data.expectedIterations() == group.iterationMax && !data.canAdd(),
            "Precondition du refus (CompositeGroupDisplay.isIterable) : maximum non nul atteint, sans ajout possible ; groupe "
                + group.iterationMin + ".." + group.iterationMax + ", jeu : " + data);

        VerifyIterationsFOMacroTest.run(ctx, data);
        Assertions.assertEquals(List.of(), visibleAlerts(ctx), "Le refus est silencieux : aucune alerte attendue");
        Evidence.capture(ctx.page, "Groupe au maximum : aucun bouton d'ajout");

        // A calibrer : bouton fabrique par le test (voir Javadoc), soumis par un vrai clic.
        forceSubmit(ctx, "fieldset-group_" + group.groupId + "_" + (data.expectedIterations() - 1), "action_addIteration",
            String.valueOf(group.id));

        VerifyIterationsFOMacroTest.run(ctx, data);
        Assertions.assertEquals(List.of(), visibleAlerts(ctx), "Le refus serveur est silencieux : aucune alerte attendue");
        Evidence.capture(ctx.page, "Apres l'ajout force : toujours " + data.expectedIterations() + " iterations");
    }

    /**
     * A calibrer (§4-bis.5) : soumet le formulaire FO par un bouton {@code name=value} injecte en tete du fieldset
     * {@code fieldsetId}, identique a ceux que la page rend quand l'action est permise, puis attend le nouveau rendu
     * (le bouton injecte disparait avec la page). Etape Allure a part, nommee comme un forcage, pour que le rapport ne
     * la confonde pas avec un geste d'usager.
     */
    @Step("Forcage a calibrer : poster {name}={value} par un bouton injecte dans {fieldsetId} (hors interface)")
    public static void forceSubmit(FormsContext ctx, String fieldsetId, String name, String value) {
        ctx.page.evaluate("([fieldset, name, value]) => { const b = document.createElement('button'); b.type = 'submit';"
            + " b.name = name; b.value = value; b.id = 'e2e_forced'; b.formNoValidate = true; b.textContent = 'force';"
            + " document.getElementById(fieldset).prepend(b); }", List.of(fieldsetId, name, value));
        Locator forced = ctx.page.locator("#e2e_forced");
        forced.click();
        forced.waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.DETACHED));
        ctx.page.waitForLoadState();
    }

    /** Alertes visibles et renseignees de la page (le theme garde des alertes vides cachees). */
    static List<String> visibleAlerts(FormsContext ctx) {
        return ctx.page.locator(".alert:visible").allInnerTexts().stream()
            .map(t -> t.replaceAll("\\s+", " ").trim()).filter(t -> !t.isEmpty()).toList();
    }

    @Test
    @DisplayName("FO : groupe de 2 a 4 iterations porte a 4, une cinquieme est refusee")
    void standaloneRefuseIterationAboveMaxFO() {
        FormsContext ctx = newLoggedInContext();
        try {
            IterationFormProvisioning.form(ctx, false);
            OpenFormFOMacroTest.run(ctx);
            AddIterationFOMacroTest.run(ctx);
            AddIterationFOMacroTest.run(ctx);
            run(ctx, IterationStateDataSet.of(4, false, true));
        } finally {
            FormsNonRegSupport.cleanup(ctx);
        }
    }
}
