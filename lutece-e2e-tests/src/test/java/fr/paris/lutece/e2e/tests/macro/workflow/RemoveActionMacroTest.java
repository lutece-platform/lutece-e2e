package fr.paris.lutece.e2e.tests.macro.workflow;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import fr.paris.lutece.e2e.tests.macro.MacroTest;
import fr.paris.lutece.e2e.tests.macro.WorkflowContext;
import fr.paris.lutece.e2e.tests.macro.WorkflowSupport;
import fr.paris.lutece.e2e.tests.macro.data.ActionDataSet;
import fr.paris.lutece.e2e.tests.macro.data.StateDataSet;
import fr.paris.lutece.e2e.tests.macro.data.WorkflowDataSet;
import fr.paris.lutece.e2e.tests.suites.SkipIsFailureExtension;
import io.qameta.allure.Param;
import io.qameta.allure.model.Parameter;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Step;
import io.qameta.allure.Story;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * Brique macro : supprimer une action d'un workflow.
 *
 * <p>Lit : {@code ctx.workflowId}, {@code ctx.actions}. Ecrit : retire le premier
 * {@link WorkflowContext.ActionRef} de {@code ctx.actions}. Resout l'id de l'action par son nom dans
 * l'onglet Actions de la fiche du workflow ; la vue {@code ConfirmRemoveAction.jsp?id_action=ID} redirige
 * vers une boite AdminMessage dont on soumet le formulaire {@code DoRemoveAction} de cet id. Effet
 * verifie : l'onglet Actions, affiche, ne porte plus aucun lien de cet id. Une action introuvable ou une
 * confirmation absente est un echec.</p>
 */
@Epic("Workflow")
@Feature("Cycle de vie du workflow")
@Story("Supprimer une action")
@Tag("macro")
@Tag("workflow")
@Tag("brick")
// Un saut d'une brique amont (creation du workflow, des etats, de l'action) est un echec du standalone.
@ExtendWith(SkipIsFailureExtension.class)
public class RemoveActionMacroTest extends MacroTest {

    @Step("Supprimer l'action")
    public static void run(@Param(excluded = true, mode = Parameter.Mode.HIDDEN) WorkflowContext ctx) {
        Assertions.assertTrue(ctx.workflowId > 0 && !ctx.actions.isEmpty(),
            "Un workflow et au moins une action doivent exister avant de supprimer une action");

        WorkflowContext.ActionRef target = ctx.actions.get(0);
        Page page = ctx.page;

        WorkflowSupport.navigate(ctx, WorkflowSupport.WF + "ModifyWorkflow.jsp?id_workflow=" + ctx.workflowId);
        WorkflowSupport.ouvrirOngletActions(page);
        int idAction = WorkflowSupport.idActionNommee(page, target.name);
        Assertions.assertTrue(idAction > 0,
            "L'action '" + target.name + "' devrait figurer dans l'onglet Actions du workflow " + ctx.workflowId);

        // Boite AdminMessage : soumettre le formulaire de suppression de CETTE action (pas un refus).
        WorkflowSupport.navigate(ctx, WorkflowSupport.WF + "ConfirmRemoveAction.jsp?id_action=" + idAction);
        Locator confirmation = page.locator("form[action*='DoRemoveAction'][action*='id_action=" + idAction + "&']");
        Assertions.assertEquals(1, confirmation.count(),
            "Formulaire de confirmation DoRemoveAction attendu pour l'action " + idAction + " ; url: " + page.url());
        confirmation.locator("button[type='submit']").first().click();
        page.waitForLoadState();

        // Effet : l'onglet Actions, bien affiche, ne porte plus de lien vers cet id.
        WorkflowSupport.navigate(ctx, WorkflowSupport.WF + "ModifyWorkflow.jsp?id_workflow=" + ctx.workflowId);
        WorkflowSupport.ouvrirOngletActions(page);
        Assertions.assertEquals(0, WorkflowSupport.liensAction(page, idAction).count(),
            "L'action " + idAction + " ('" + target.name + "') ne devrait plus apparaitre apres suppression");

        ctx.actions.remove(target);
    }

    @Test
    @DisplayName("Supprimer une action (auto-provisionnement workflow + 2 etats + action)")
    void standalone() {
        login();
        WorkflowContext ctx = new WorkflowContext(page, BASE_URL, newSuffix());
        CreateWorkflowMacroTest.run(ctx, WorkflowDataSet.defaults());
        AddStateMacroTest.run(ctx, StateDataSet.initial("Etat initial"));
        AddStateMacroTest.run(ctx, StateDataSet.of("Etat final"));
        AddActionMacroTest.run(ctx, ActionDataSet.defaults());
        run(ctx);
    }
}
