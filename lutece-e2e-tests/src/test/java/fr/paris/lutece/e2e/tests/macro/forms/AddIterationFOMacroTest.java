package fr.paris.lutece.e2e.tests.macro.forms;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.TimeoutError;
import com.microsoft.playwright.options.AriaRole;
import com.microsoft.playwright.options.WaitForSelectorState;
import fr.paris.lutece.e2e.tests.macro.Evidence;
import fr.paris.lutece.e2e.tests.macro.FormsContext;
import fr.paris.lutece.e2e.tests.macro.FormsNonRegSupport;
import fr.paris.lutece.e2e.tests.macro.MacroSupport;
import fr.paris.lutece.e2e.tests.macro.MacroTest;
import fr.paris.lutece.e2e.tests.suites.SkipIsFailureExtension;
import fr.paris.lutece.e2e.tests.macro.data.FormDataSet;
import fr.paris.lutece.e2e.tests.macro.data.GroupDataSet;
import fr.paris.lutece.e2e.tests.macro.data.GroupTargetDataSet;
import fr.paris.lutece.e2e.tests.macro.data.PublishDataSet;
import fr.paris.lutece.e2e.tests.macro.data.QuestionDataSet;
import fr.paris.lutece.e2e.tests.macro.data.QuestionType;
import fr.paris.lutece.e2e.tests.macro.data.StepDataSet;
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

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Brique macro (front office) : ajouter une iteration a un groupe repetable du formulaire publie.
 *
 * <p>Lit : {@code ctx.formId}, {@code ctx.groups[]} ({@code groupId}, {@code id}, {@code title},
 * {@code iterationMax}). Ecrit : rien (le nombre d'iterations vit dans la session FO de l'usager).</p>
 *
 * <p>Ouvre l'etape courante du formulaire publie et retient le premier groupe repetable du contexte
 * ({@code iterationMax != 1}, id technique resolu par CreateGroup) rendu sur la page. Exige le bouton
 * {@code button[name=action_addIteration]} de valeur = id d'affichage du groupe, porte par la derniere
 * iteration ({@code group_add_<groupId>_<n-1>}) : son absence est un echec, jamais un saut. Clique, attend
 * que ce bouton soit detache (la page est rechargee par le post), puis relit les iterations comme
 * {@link VerifyIterationsFOMacroTest}.</p>
 *
 * <p>Effet prouve : le groupe passe d'exactement n a exactement n+1 iterations, d'indices contigus
 * {@code fieldset-group_<groupId>_0..n}. Pourquoi : un refus d'ajout est silencieux
 * ({@code CompositeGroupDisplay.isIterable}), seul l'etat relu l'atteste ; un selecteur large aurait
 * compte d'autres blocs.</p>
 */
@Epic("Forms")
@Feature("Front Office")
@Story("Ajouter une iteration de groupe repetable en FO")
@Tag("macro")
@Tag("forms")
@Tag("brick")
// Un saut d'une brique amont (Publish, OpenFormFO, ValidateSummary gardent des Assumptions) est un echec du standalone.
@ExtendWith(SkipIsFailureExtension.class)
public class AddIterationFOMacroTest extends MacroTest {

    /**
     * Selecteur large de blocs d'iteration, garde pour {@link RemoveIterationFOMacroTest} seulement : {@link #run}
     * vise les {@code fieldset-group_<groupId>_<k>} du groupe.
     *
     * <p>Sur cette version, le template FO {@code view_group.html} rend chaque iteration comme
     * {@code <fieldset class="step-group-item" id="group_<id>_<index>">} : c'est le selecteur principal.
     * Les autres classes/attributs restent en repli pour d'eventuelles autres versions de markup.</p>
     */
    static final String ITERATION_BLOCK =
        ".step-group-item, .form-iteration, .iteration, [class*='iteration'], [data-iteration], [id*='iteration']";

    private static final Pattern ADD = Pattern.compile("ajouter", Pattern.CASE_INSENSITIVE);

    @Step("Ajouter une iteration de groupe repetable en front office")
    public static void run(@Param(excluded = true, mode = Parameter.Mode.HIDDEN) FormsContext ctx) {
        Assertions.assertTrue(ctx.formId > 0,
            "Un formulaire publie doit exister (ctx.formId) avant la verification FO");

        Page page = openPublishedForm(ctx);
        MacroSupport.exigerPresent(page.locator("form#form-validate"),
            "Le formulaire FO doit etre affiche (url " + page.url() + ")");
        FormsContext.GroupRef group = repeatableGroupOnPage(ctx);

        List<Map<String, Object>> before = VerifyIterationsFOMacroTest.read(ctx, group.groupId);
        int n = before.size();
        Assertions.assertEquals(contiguousIds(group.groupId, n), ids(before),
            "Iterations contigues attendues avant l'ajout : " + before);
        String addId = "group_add_" + group.groupId + "_" + (n - 1);
        Locator add = page.locator("form#form-validate button[name='action_addIteration'][value='" + group.id + "']");
        MacroSupport.exigerVisible(add, "Le groupe '" + group.title + "' (" + n + " iterations, max "
            + group.iterationMax + ") doit proposer l'ajout d'une iteration : " + before);
        Assertions.assertEquals(1, add.count(), "Un seul bouton d'ajout attendu pour le groupe '" + group.title + "'");
        Assertions.assertEquals(addId, add.getAttribute("id"), "Le bouton d'ajout doit etre celui de la derniere iteration");

        add.click();
        try {
            page.locator("[id='" + addId + "']").waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.DETACHED));
        } catch (TimeoutError e) {
            Assertions.fail("La page n'a pas ete rechargee apres l'ajout d'iteration (bouton " + addId
                + " toujours present) : iterations " + VerifyIterationsFOMacroTest.read(ctx, group.groupId), e);
        }
        page.waitForLoadState();
        MacroSupport.exigerPresent(page.locator("form#form-validate fieldset[id^='fieldset-group_" + group.groupId + "_']"),
            "Le formulaire FO recharge doit afficher le groupe " + group.groupId + " (url " + page.url() + ")");

        List<Map<String, Object>> after = VerifyIterationsFOMacroTest.read(ctx, group.groupId);
        Evidence.texte("Iterations FO du groupe " + group.groupId + " avant et apres ajout", before + "\n" + after);
        Assertions.assertEquals(contiguousIds(group.groupId, n + 1), ids(after),
            "Le groupe '" + group.title + "' doit passer de " + n + " a exactement " + (n + 1) + " iterations");
    }

    /**
     * Premier groupe repetable du contexte rendu sur la page FO courante. Echec (pas de saut) s'il n'y en a pas.
     */
    static FormsContext.GroupRef repeatableGroupOnPage(FormsContext ctx) {
        for (FormsContext.GroupRef group : ctx.groups) {
            if (group.groupId > 0 && group.iterationMax != 1
                && !VerifyIterationsFOMacroTest.read(ctx, group.groupId).isEmpty()) {
                return group;
            }
        }
        Assertions.fail("Aucun groupe repetable du contexte n'est rendu sur la page FO (url " + ctx.page.url()
            + ") ; groupes : " + ctx.groups.stream().map(g -> g.title + "#" + g.groupId + "[" + g.iterationMin + ".."
            + g.iterationMax + "]").toList() + " ; fieldsets : " + ctx.page.locator("fieldset[id^='fieldset-group_']")
            .evaluateAll("fs => fs.map(f => f.id)"));
        return null;
    }

    private static List<String> contiguousIds(int groupId, int count) {
        List<String> ids = new ArrayList<>();
        for (int k = 0; k < count; k++) {
            ids.add("fieldset-group_" + groupId + "_" + k);
        }
        return ids;
    }

    private static List<Object> ids(List<Map<String, Object>> iterations) {
        return iterations.stream().map(i -> i.get("id")).toList();
    }

    // === Navigation FO ===

    static Page openPublishedForm(FormsContext ctx) {
        MacroSupport.navigate(ctx, "/jsp/site/Portal.jsp?page=forms&view=stepView&id_form=" + ctx.formId);
        Page page = ctx.page;
        page.waitForLoadState();
        dismissOffcanvas(page);
        return page;
    }

    static void dismissOffcanvas(Page page) {
        Locator backdrop = page.locator(".offcanvas-backdrop");
        if (backdrop.count() > 0) {
            page.keyboard().press("Escape");
            try {
                backdrop.first().waitFor(new Locator.WaitForOptions()
                    .setState(WaitForSelectorState.HIDDEN).setTimeout(3000));
            } catch (RuntimeException ignored) {
                // backdrop persistant : on continue au mieux
            }
        }
    }

    // === Iterations ===

    static int countIterationBlocks(Page page) {
        try {
            return page.locator(ITERATION_BLOCK).count();
        } catch (RuntimeException e) {
            return 0;
        }
    }

    /** Cherche un controle d'ajout d'iteration (par attributs specifiques puis par libelle). */
    static Locator iterationAddControl(Page page) {
        String[] cssCandidates = {
            "a[href*='add_iteration']", "a[href*='addIteration']",
            "button[name*='add_iteration']", "button[name*='addIteration']",
            "[class*='add-iteration']", ".forms-add-iteration"
        };
        for (String selector : cssCandidates) {
            Locator loc = page.locator(selector);
            if (loc.count() > 0 && loc.first().isVisible()) {
                return loc.first();
            }
        }
        // Repli par libelle : bouton/lien "Ajouter" situe dans un bloc d'iteration.
        Locator iterationScopedAdd = page.locator(ITERATION_BLOCK)
            .getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName(ADD));
        if (iterationScopedAdd.count() > 0 && iterationScopedAdd.first().isVisible()) {
            return iterationScopedAdd.first();
        }
        Locator iterationScopedAddLink = page.locator(ITERATION_BLOCK)
            .getByRole(AriaRole.LINK, new Locator.GetByRoleOptions().setName(ADD));
        if (iterationScopedAddLink.count() > 0 && iterationScopedAddLink.first().isVisible()) {
            return iterationScopedAddLink.first();
        }
        return null;
    }

    @Test
    @DisplayName("Ajouter une iteration en FO (provisionnement + groupe repetable + publication)")
    void standalone() {
        FormsContext ctx = newLoggedInContext();
        try {
            CreateFormMacroTest.run(ctx, FormDataSet.defaults());
            CreateStepMacroTest.run(ctx, StepDataSet.finalStep("Etape unique"));
            AddQuestionMacroTest.run(ctx, QuestionDataSet.of(QuestionType.TEXT, "Question iterable"));
            // Groupe repetable + question deplacee dedans : sans membre, le groupe FO ne rend aucun bloc
            // d'iteration (view_group.html n'itere que sur les enfants du groupe).
            CreateGroupMacroTest.run(ctx, GroupDataSet.repeatable("Macro Groupe repetable"));
            MoveQuestionIntoGroupMacroTest.run(ctx, GroupTargetDataSet.of(0, 0));
            PublishFormMacroTest.run(ctx, PublishDataSet.defaults());
            run(ctx);
        } finally {
            FormsNonRegSupport.cleanup(ctx);
        }
    }
}
