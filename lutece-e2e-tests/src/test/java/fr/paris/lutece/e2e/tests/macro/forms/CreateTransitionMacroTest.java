package fr.paris.lutece.e2e.tests.macro.forms;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.SelectOption;
import fr.paris.lutece.e2e.tests.macro.FormsContext;
import fr.paris.lutece.e2e.tests.macro.FormsNonRegSupport;
import fr.paris.lutece.e2e.tests.macro.MacroSupport;
import fr.paris.lutece.e2e.tests.macro.MacroTest;
import fr.paris.lutece.e2e.tests.macro.data.FormDataSet;
import fr.paris.lutece.e2e.tests.macro.data.StepDataSet;
import fr.paris.lutece.e2e.tests.macro.data.TransitionDataSet;
import fr.paris.lutece.e2e.tests.macro.data.TransitionTargetsDataSet;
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

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Brique macro : creer une transition entre une etape source et une etape cible.
 *
 * <p>Chemin reel : liste des transitions de l'etape source (amorce du JspBean), puis
 * {@code view=createTransition&id_step=S} : select {@code nextStep} (valeur = id de l'etape cible) et bouton
 * {@code action_createTransition}. Effet prouve par difference d'ensembles des ids de transitions de l'etape source
 * ({@link FormsNonRegSupport#transitionsFrom}) : exactement une nouvelle transition, dont la carte nomme l'etape
 * cible.</p>
 *
 * <p>Precondition : la cible ne doit pas deja etre liee a la source. Forms cree d'office la transition
 * « etape precedente -> nouvelle etape » a la creation d'une etape (FORMS-546) et retire de la liste les cibles deja
 * liees ; depuis LUT-33722, l'ecran n'affiche plus de select du tout quand aucune cible n'est disponible. La brique
 * echoue alors en le disant. Jusqu'au 2026-11-27, elle attendait le select, ne selectionnait rien sans le signaler
 * et trouvait la transition automatique a sa verification : elle passait sans rien creer.</p>
 *
 * <p>Lit : {@code ctx.formId}, {@code ctx.steps}. Ecrit : ajoute l'id cree a {@code ctx.transitionIds}.</p>
 */
@Epic("Forms")
@Feature("Transitions")
@Story("Creer une transition")
@Tag("macro")
@Tag("forms")
@Tag("brick")
public class CreateTransitionMacroTest extends MacroTest {

    @Step("Creer une transition entre deux etapes")
    public static void run(@Param(excluded = true, mode = Parameter.Mode.HIDDEN) FormsContext ctx, TransitionDataSet data) {
        Assertions.assertTrue(ctx.formId > 0, "Un formulaire doit exister (ctx.formId) avant de creer une transition");
        int maxIndex = Math.max(data.fromStepIndex(), data.toStepIndex());
        Assertions.assertTrue(ctx.steps.size() > maxIndex,
            "Les etapes source et cible doivent exister (ctx.steps) avant de creer une transition");

        FormsContext.StepRef fromStep = ctx.steps.get(data.fromStepIndex());
        FormsContext.StepRef toStep = ctx.steps.get(data.toStepIndex());
        Page page = ctx.page;

        // La lecture de la liste amorce aussi le FormTransitionJspBean (session) : il ne peuple son _form que par
        // cette vue, sans quoi detectCircularTransition() leve un NullPointerException a la creation.
        Map<Integer, List<String>> before = FormsNonRegSupport.transitionsFrom(ctx, fromStep.id);

        MacroSupport.navigate(ctx,
            MacroSupport.FORMS + "ManageTransitions.jsp?view=createTransition&id_step=" + fromStep.id);
        Locator select = page.locator("form#create_transition select[name='nextStep']");
        Assertions.assertEquals(1, select.count(), "L'ecran de creation de transition de '" + fromStep.title
            + "' ne propose aucune etape cible (cibles deja liees ?) ; transitions existantes : " + before
            + " ; ecran : " + page.locator("main, body").first().innerText().replaceAll("\\s+", " "));
        Assertions.assertEquals(1, select.locator("option[value='" + toStep.id + "']").count(),
            "L'etape '" + toStep.title + "' (" + toStep.id + ") doit etre proposee comme cible ; options : "
                + select.locator("option").allTextContents() + " ; transitions existantes : " + before);
        select.selectOption(new SelectOption().setValue(String.valueOf(toStep.id)));
        page.locator("button[name='action_createTransition']").click();
        page.waitForLoadState();
        Assertions.assertFalse(page.locator("body").innerText().contains("Internal error"),
            "La creation de transition a provoque une erreur serveur (Internal error)");

        // Le message « Liaison creee » ne prouve rien : Lutece l'affiche aussi quand il refuse la liaison.
        Map<Integer, List<String>> after = FormsNonRegSupport.transitionsFrom(ctx, fromStep.id);
        List<Integer> fresh = FormsNonRegSupport.newIds(after.keySet(), new ArrayList<>(before.keySet()));
        Assertions.assertEquals(1, fresh.size(),
            "Exactement une transition nouvelle attendue au depart de '" + fromStep.title + "' ; avant " + before
                + ", apres " + after);
        int id = fresh.get(0);
        Assertions.assertTrue(after.get(id).contains(toStep.title),
            "La transition " + id + " doit mener a '" + toStep.title + "' : " + after.get(id));
        Assertions.assertTrue(after.keySet().containsAll(before.keySet()), "Aucune transition ne doit disparaitre : avant "
            + before + ", apres " + after);
        ctx.transitionIds.add(id);
    }

    @Test
    @DisplayName("Creer une transition A -> C (auto-provisionnement formulaire + 3 etapes)")
    void standalone() {
        FormsContext ctx = newLoggedInContext();
        try {
            CreateFormMacroTest.run(ctx, FormDataSet.defaults());
            CreateStepMacroTest.run(ctx, StepDataSet.of("Etape A"));
            CreateStepMacroTest.run(ctx, StepDataSet.of("Etape B"));
            CreateStepMacroTest.run(ctx, StepDataSet.finalStep("Etape C"));
            // Transitions automatiques A -> B et B -> C (etape precedente par defaut) : A -> C reste a creer.
            VerifyTransitionTargetsMacroTest.run(ctx, TransitionTargetsDataSet.of(0, 1));
            run(ctx, TransitionDataSet.of(0, 2));
            VerifyTransitionTargetsMacroTest.run(ctx, TransitionTargetsDataSet.of(0, 1, 2));
        } finally {
            FormsNonRegSupport.cleanup(ctx);
        }
    }
}
