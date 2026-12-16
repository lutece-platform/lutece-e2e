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
 * Brique macro : renommer une action d'un workflow.
 *
 * <p>Lit : {@code ctx.workflowId}, {@code ctx.actions}. Ecrit : met a jour le nom du premier
 * {@link WorkflowContext.ActionRef}. Resout l'id de l'action par son nom dans l'onglet Actions de la
 * fiche du workflow, ouvre {@code ModifyAction.jsp?id_action=ID}, remplace le champ nom puis enregistre
 * (les etats source/cible restent preremplis). Effet verifie : le lien de cet id porte le nouveau nom
 * dans l'onglet Actions. Une action introuvable ou un champ nom absent est un echec.</p>
 */
@Epic("Workflow")
@Feature("Cycle de vie du workflow")
@Story("Renommer une action")
@Tag("macro")
@Tag("workflow")
@Tag("brick")
// Un saut d'une brique amont (creation du workflow, des etats, de l'action) est un echec du standalone.
@ExtendWith(SkipIsFailureExtension.class)
public class ModifyActionMacroTest extends MacroTest {

    @Step("Renommer l'action")
    public static void run(@Param(excluded = true, mode = Parameter.Mode.HIDDEN) WorkflowContext ctx, ActionDataSet data) {
        Assertions.assertTrue(ctx.workflowId > 0 && !ctx.actions.isEmpty(),
            "Un workflow et au moins une action doivent exister avant de renommer une action");

        WorkflowContext.ActionRef target = ctx.actions.get(0);
        Page page = ctx.page;
        String newName = data.name();

        WorkflowSupport.navigate(ctx, WorkflowSupport.WF + "ModifyWorkflow.jsp?id_workflow=" + ctx.workflowId);
        WorkflowSupport.ouvrirOngletActions(page);
        int idAction = WorkflowSupport.idActionNommee(page, target.name);
        Assertions.assertTrue(idAction > 0,
            "L'action '" + target.name + "' devrait figurer dans l'onglet Actions du workflow " + ctx.workflowId);

        WorkflowSupport.navigate(ctx, WorkflowSupport.WF + "ModifyAction.jsp?id_action=" + idAction);
        Locator nameInput = page.locator("input[name='name']");
        Assertions.assertTrue(nameInput.count() > 0 && nameInput.first().isVisible(),
            "Champ nom attendu sur ModifyAction.jsp?id_action=" + idAction);
        nameInput.first().fill(newName);
        // Bouton submit name='save' (title + icone, pas de texte "Enregistrer").
        page.locator("button[name='save']").first().click();
        page.waitForLoadState();
        dismissAdminMessage(page);

        // Succes = redirection hors de ModifyAction (une erreur resterait sur ModifyAction.jsp).
        Assertions.assertFalse(page.url().contains("ModifyAction.jsp"),
            "Le renommage de l'action aurait du rediriger hors de ModifyAction ; url: " + page.url());

        // Effet : l'action porte son nouveau nom dans l'onglet Actions du workflow.
        WorkflowSupport.navigate(ctx, WorkflowSupport.WF + "ModifyWorkflow.jsp?id_workflow=" + ctx.workflowId);
        WorkflowSupport.ouvrirOngletActions(page);
        Assertions.assertEquals(idAction, WorkflowSupport.idActionNommee(page, newName),
            "L'action " + idAction + " devrait apparaitre sous le nom '" + newName + "' dans l'onglet Actions");

        target.name = newName;
    }

    private static void dismissAdminMessage(Page page) {
        if (page.url().contains("AdminMessage")) {
            Locator ok = page.getByText("OK", new Page.GetByTextOptions().setExact(true));
            if (ok.count() > 0 && ok.first().isVisible()) {
                ok.first().click();
                page.waitForLoadState();
            }
        }
    }

    @Test
    @DisplayName("Renommer une action (auto-provisionnement workflow + 2 etats + action)")
    void standalone() {
        login();
        WorkflowContext ctx = new WorkflowContext(page, BASE_URL, newSuffix());
        CreateWorkflowMacroTest.run(ctx, WorkflowDataSet.defaults());
        AddStateMacroTest.run(ctx, StateDataSet.initial("Etat initial"));
        AddStateMacroTest.run(ctx, StateDataSet.of("Etat final"));
        AddActionMacroTest.run(ctx, ActionDataSet.defaults());
        run(ctx, ActionDataSet.of("Action renommee", 0, 1));
    }
}
