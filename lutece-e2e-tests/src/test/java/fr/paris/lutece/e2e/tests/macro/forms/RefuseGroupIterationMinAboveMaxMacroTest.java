package fr.paris.lutece.e2e.tests.macro.forms;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import fr.paris.lutece.e2e.tests.macro.Evidence;
import fr.paris.lutece.e2e.tests.macro.FormsContext;
import fr.paris.lutece.e2e.tests.macro.FormsNonRegSupport;
import fr.paris.lutece.e2e.tests.macro.MacroSupport;
import fr.paris.lutece.e2e.tests.macro.MacroTest;
import fr.paris.lutece.e2e.tests.macro.data.FormDataSet;
import fr.paris.lutece.e2e.tests.macro.data.GroupDataSet;
import fr.paris.lutece.e2e.tests.macro.data.StepDataSet;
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

import java.util.List;
import java.util.Map;

/**
 * Brique negative : le back-office refuse un groupe dont le minimum d'iterations depasse le maximum.
 *
 * <p>Regle lue dans le JspBean, pas dans le libelle : {@code AbstractFormQuestionJspBean.validateGroup}
 * ({@code AbstractFormQuestionJspBean.java:848}) refuse quand {@code iterationMax != 0 && iterationMin >
 * iterationMax}. Un maximum a 0 (illimite) n'est donc jamais refuse : la brique exige un jeu qui remplit la
 * condition, sinon elle echoue sur sa precondition au lieu de « prouver » un refus qui n'aura pas lieu.</p>
 *
 * <p>Message asserte la ou il est rendu : liste {@code #messages_errors_div.alert-danger li} de l'ecran de creation,
 * sur lequel le serveur renvoie l'usager ({@code view=createGroup}). Absence d'effet prouvee par l'etat persiste :
 * les cartes de groupe de l'etape ({@code #group-<id_display>}) sont les memes avant et apres, et aucune ne porte le
 * titre refuse.</p>
 *
 * <p>Lit : {@code ctx.steps}. Ecrit : rien.</p>
 */
@Epic("Forms")
@Feature("Groupes")
@Story("Refuser un minimum d'iterations superieur au maximum")
@Tag("macro")
@Tag("forms")
@Tag("brick")
public class RefuseGroupIterationMinAboveMaxMacroTest extends MacroTest {

    static final String MESSAGE = "Le nombre d'itération minimum ne peut pas être supérieur au nombre d'itération maximum";

    @Step("Refuser un groupe dont le minimum d'iterations depasse le maximum")
    public static void run(@Param(excluded = true, mode = Parameter.Mode.HIDDEN) FormsContext ctx, GroupDataSet data) {
        Assertions.assertTrue(ctx.formId > 0 && !ctx.steps.isEmpty(), "Un formulaire et une etape doivent exister");
        Assertions.assertTrue(data.iterationMax() != 0 && data.iterationMin() > data.iterationMax(),
            "Precondition du refus (AbstractFormQuestionJspBean.validateGroup) : maximum non nul et minimum superieur ; jeu : "
                + data.iterationMin() + ".." + data.iterationMax());
        FormsContext.StepRef step = data.stepIndex() == null ? ctx.lastStep() : ctx.steps.get(data.stepIndex());
        String title = data.title() + " " + ctx.runSuffix;
        Page page = ctx.page;

        Map<Integer, String> before = FormsNonRegSupport.groupsOfStep(ctx, step.id);

        MacroSupport.navigate(ctx, MacroSupport.FORMS + "ManageQuestions.jsp?view=createGroup&id_step=" + step.id);
        page.locator("#group-title").fill(title);
        CreateGroupMacroTest.fillIterations(page, data.iterationMin(), data.iterationMax());
        page.locator("button[name='action_createGroup']").click();
        page.waitForLoadState();

        verifyRefused(ctx, step.id, before, title);
    }

    /**
     * Exige, sur la page rendue apres la soumission, le message de refus et le retour sur l'ecran de creation, puis
     * relit les groupes de l'etape : memes cartes qu'avant ({@code before}), aucune au titre refuse.
     */
    public static void verifyRefused(FormsContext ctx, int stepId, Map<Integer, String> before, String title) {
        Page page = ctx.page;
        Locator errors = page.locator("#messages_errors_div.alert-danger li");
        MacroSupport.exigerVisible(errors, "Le refus doit s'afficher dans #messages_errors_div (url " + page.url()
            + ", alertes : " + page.locator(".alert:visible").allInnerTexts() + ")");
        List<String> messages = errors.allInnerTexts().stream().map(t -> t.replaceAll("\\s+", " ").trim()).toList();
        Evidence.capture(page, "Refus du minimum d'iterations superieur au maximum");
        Assertions.assertEquals(List.of(MESSAGE), messages, "Message de refus de l'ecran de creation du groupe");
        Assertions.assertTrue(page.url().contains("view=createGroup"),
            "Le serveur doit renvoyer l'usager sur l'ecran de creation du groupe ; url : " + page.url());

        Map<Integer, String> after = FormsNonRegSupport.groupsOfStep(ctx, stepId);
        Assertions.assertEquals(before.keySet(), after.keySet(), "Le refus ne doit creer aucun groupe dans l'etape " + stepId);
        Assertions.assertFalse(after.containsValue(title), "Aucun groupe ne doit porter le titre refuse '" + title + "' : " + after);
    }

    @Test
    @DisplayName("Refuser un groupe de 5 a 4 iterations")
    void standaloneRefuseGroupIterationMinAboveMax() {
        FormsContext ctx = newLoggedInContext();
        try {
            CreateFormMacroTest.run(ctx, FormDataSet.defaults());
            CreateStepMacroTest.run(ctx, StepDataSet.finalStep("Etape unique"));
            CreateGroupMacroTest.run(ctx, GroupDataSet.repeatable("Personnes", 2, 4));
            run(ctx, GroupDataSet.repeatable("Personnes refuse", 5, 4));
        } finally {
            FormsNonRegSupport.cleanup(ctx);
        }
    }
}
