package fr.paris.lutece.e2e.tests.macro.forms;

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
 * Brique negative FO : un groupe repetable a son minimum n'accepte pas le retrait d'une iteration.
 *
 * <p>Regle lue dans le code : {@code CompositeGroupDisplay.removeIteration} ({@code CompositeGroupDisplay.java:437})
 * revient sans effet quand l'index est hors bornes ou quand le nombre d'iterations est deja inferieur ou egal au
 * minimum. Precondition exigee : la page affiche exactement le minimum du groupe.</p>
 *
 * <p>Le refus est silencieux : la brique asserte, sur le chemin reel, l'absence de tout bouton de retrait
 * ({@link VerifyIterationsFOMacroTest}) et l'absence d'alerte. Puis, pour prouver que le <b>serveur</b> refuse, elle
 * soumet le formulaire par un bouton {@code action_removeIteration} injecte, identique a celui que la page rend au-dessus
 * du minimum (valeur {@code <groupId>_0}), et relit l'etat : toujours le minimum. <b>A calibrer (§4-bis.5)</b> : bouton
 * fabrique par le test faute de chemin reel vers le refus serveur ; effet relu dans l'interface.</p>
 *
 * <p>Lit : {@code ctx.groups[]}. Ecrit : rien.</p>
 */
@Epic("Forms")
@Feature("Front Office")
@Story("Refuser le retrait d'une iteration sous le minimum")
@Tag("macro")
@Tag("forms")
@Tag("brick")
// Un saut d'une brique amont (Publish, OpenFormFO, ValidateSummary gardent des Assumptions) est un echec du standalone.
@ExtendWith(SkipIsFailureExtension.class)
public class RefuseIterationBelowMinFOMacroTest extends MacroTest {

    @Step("Refuser le retrait d'une iteration sous le minimum du groupe {data.groupIndex}")
    public static void run(@Param(excluded = true, mode = Parameter.Mode.HIDDEN) FormsContext ctx, IterationStateDataSet data) {
        FormsContext.GroupRef group = ctx.groups.get(data.groupIndex());
        Assertions.assertTrue(data.expectedIterations() == group.iterationMin && !data.canRemove(),
            "Precondition du refus (CompositeGroupDisplay.removeIteration) : minimum atteint, sans retrait possible ; groupe "
                + group.iterationMin + ".." + group.iterationMax + ", jeu : " + data);

        VerifyIterationsFOMacroTest.run(ctx, data);
        Assertions.assertEquals(List.of(), RefuseIterationAboveMaxFOMacroTest.visibleAlerts(ctx), "Aucune alerte attendue");
        Evidence.capture(ctx.page, "Groupe au minimum : aucun bouton de retrait");

        // A calibrer : bouton fabrique par le test (voir Javadoc), soumis par un vrai clic.
        RefuseIterationAboveMaxFOMacroTest.forceSubmit(ctx, "fieldset-group_" + group.groupId + "_0", "action_removeIteration",
            group.groupId + "_0");

        VerifyIterationsFOMacroTest.run(ctx, data);
        Assertions.assertEquals(List.of(), RefuseIterationAboveMaxFOMacroTest.visibleAlerts(ctx),
            "Le refus serveur est silencieux : aucune alerte attendue");
        Evidence.capture(ctx.page, "Apres le retrait force : toujours " + data.expectedIterations() + " iterations");
    }

    @Test
    @DisplayName("FO : groupe de 2 a 4 iterations ouvert a 2, le retrait d'une iteration est refuse")
    void standaloneRefuseIterationBelowMinFO() {
        FormsContext ctx = newLoggedInContext();
        try {
            IterationFormProvisioning.form(ctx, false);
            OpenFormFOMacroTest.run(ctx);
            run(ctx, IterationStateDataSet.of(2, true, false));
        } finally {
            FormsNonRegSupport.cleanup(ctx);
        }
    }
}
