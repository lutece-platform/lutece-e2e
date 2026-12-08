package fr.paris.lutece.e2e.tests.macro.forms;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import fr.paris.lutece.e2e.tests.macro.FormsContext;
import fr.paris.lutece.e2e.tests.macro.FormsNonRegSupport;
import fr.paris.lutece.e2e.tests.macro.MacroSupport;
import fr.paris.lutece.e2e.tests.macro.MacroTest;
import fr.paris.lutece.e2e.tests.macro.data.FormDataSet;
import fr.paris.lutece.e2e.tests.macro.data.GroupDataSet;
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

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Brique macro : creer un groupe (regroupement) dans une etape, repetable ou non.
 *
 * <p>Chemin : ecran {@code ManageQuestions.jsp?view=createGroup&id_step=S}, champ {@code #group-title} ; pour un
 * groupe repetable, accordeon « Gerer l'iteration du groupe » ({@code button[data-bs-target='#iterate_groupChild']})
 * puis {@code #iterationMin} et {@code #iterationMax} ; bouton {@code action_createGroup}.</p>
 *
 * <p>Effet prouve sur l'etat persiste, pas sur le toast « Groupe créé » : (1) le groupe est identifie par difference
 * des cartes {@code #group-<id_display>} de l'etape avant / apres (§4-bis.3), son titre relu egal au titre saisi ;
 * (2) son id technique {@code id_group} est lu sur le lien {@code view=modifyGroup} de sa carte ; (3) ses bornes
 * d'iteration sont relues sur son ecran de modification ({@code FormsNonRegSupport.groupIterations}) et doivent
 * valoir celles du jeu. La relecture des bornes est la seule preuve qu'un minimum a bien ete pris en compte : l'ecran
 * accepte le formulaire meme si un champ masque n'a pas ete renseigne (releve du 2026-12-07, minimum laisse a 1).</p>
 *
 * <p>Lit : {@code ctx.formId}, {@code ctx.steps}. Ecrit : ajoute un {@link FormsContext.GroupRef} a {@code ctx.groups}
 * ({@code id} = id d'affichage, qui sert de {@code id_parent} lors d'un deplacement ; {@code groupId} = id_group ;
 * bornes relues). Laisse la page sur la liste des questions de l'etape.</p>
 */
@Epic("Forms")
@Feature("Groupes")
@Story("Creer un groupe (regroupement)")
@Tag("macro")
@Tag("forms")
@Tag("brick")
public class CreateGroupMacroTest extends MacroTest {

    @Step("Creer un groupe (regroupement)")
    public static void run(@Param(excluded = true, mode = Parameter.Mode.HIDDEN) FormsContext ctx, GroupDataSet data) {
        Assertions.assertTrue(ctx.formId > 0 && !ctx.steps.isEmpty(),
            "Un formulaire et au moins une etape doivent exister avant de creer un groupe");

        FormsContext.StepRef step = data.stepIndex() == null
            ? ctx.lastStep()
            : ctx.steps.get(data.stepIndex());
        String title = data.title() + " " + ctx.runSuffix;
        Page page = ctx.page;

        Map<Integer, String> before = FormsNonRegSupport.groupsOfStep(ctx, step.id);

        // Navigation par URL vers le formulaire de creation de groupe. Le BO expose aussi un bouton
        // offcanvas "Ajouter un Regroupement", mais il charge ce meme formulaire dans une iframe :
        // la navigation directe est plus fiable et respecte la convention "navigation entre pages = URL".
        MacroSupport.navigate(ctx, MacroSupport.FORMS
            + "ManageQuestions.jsp?view=createGroup&id_step=" + step.id);
        fillGroupForm(page, title, data.iterationMin(), data.iterationMax());

        page.locator("button[name='action_createGroup']").click();
        page.waitForLoadState();

        Map<Integer, String> after = FormsNonRegSupport.groupsOfStep(ctx, step.id);
        List<Integer> fresh = new ArrayList<>(after.keySet());
        fresh.removeAll(before.keySet());
        Assertions.assertEquals(1, fresh.size(), "Exactement un groupe nouveau attendu dans l'etape " + step.id
            + " ; avant : " + before + ", apres : " + after + " (alertes : " + alerts(page) + ")");
        int display = fresh.get(0);
        Assertions.assertEquals(title, after.get(display), "Titre relu du groupe " + display);
        int groupId = groupIdOf(ctx, display);

        FormsContext.GroupRef ref = new FormsContext.GroupRef(display, title, step.id);
        ref.groupId = groupId;
        // Enregistre avant la relecture des bornes : un echec laisse le groupe connu du contexte.
        ctx.groups.add(ref);

        verifyIterations(ctx, ref, data.iterationMin(), data.iterationMax());

        MacroSupport.navigate(ctx, MacroSupport.FORMS + "ManageQuestions.jsp?view=manageQuestions&id_step=" + step.id);
    }

    /**
     * Relit les bornes d'iteration du groupe sur son ecran de modification et exige {@code min..max} ; les reporte dans
     * la reference du contexte une fois prouvees.
     */
    public static void verifyIterations(FormsContext ctx, FormsContext.GroupRef ref, int min, int max) {
        String read = FormsNonRegSupport.groupIterations(ctx, ref.stepId, ref.groupId);
        Assertions.assertEquals(min + ".." + max, read, "Bornes d'iteration relues du groupe " + ref.groupId + " (min..max)");
        ref.iterationMin = min;
        ref.iterationMax = max;
    }

    /**
     * Renseigne le formulaire de creation d'un groupe.
     *
     * <p>Un groupe simple (1 / 1, valeurs par defaut de l'ecran) laisse l'accordeon ferme, comportement historique
     * des appelants. Sinon les deux bornes sont posees ({@link #fillIterations}).</p>
     */
    private static void fillGroupForm(Page page, String title, int min, int max) {
        page.locator("#group-title").fill(title);
        if (min != 1 || max != 1) {
            fillIterations(page, min, max);
        }
    }

    /**
     * Pose les bornes d'iteration sur l'ecran de creation ou de modification d'un groupe : ouvre l'accordeon
     * « Gerer l'iteration du groupe » s'il est replie (creation ; il est ouvert d'office en modification), puis
     * renseigne {@code #iterationMin} et {@code #iterationMax}.
     *
     * @param page ecran de creation ou de modification du groupe
     * @param min  nombre minimum d'iterations
     * @param max  nombre maximum d'iterations (0 = illimite)
     */
    public static void fillIterations(Page page, int min, int max) {
        Locator minField = page.locator("#iterationMin");
        if (!minField.isVisible()) {
            page.locator("button[data-bs-target='#iterate_groupChild']").click();
        }
        MacroSupport.exigerVisible(minField, "Le champ du nombre minimum d'iterations doit s'afficher dans l'accordeon");
        minField.fill(String.valueOf(min));
        page.locator("#iterationMax").fill(String.valueOf(max));
    }

    /**
     * Id technique ({@code id_group}) du groupe dont la carte est {@code #group-<display>}, lu sur le lien de
     * modification de l'en-tete de la carte (la carte contient aussi les groupes enfants : en-tete seul).
     */
    static int groupIdOf(FormsContext ctx, int display) {
        String url = FormsNonRegSupport.actionUrl(ctx, "#btn-modify-group-" + display + ", #group-" + display + " > .card-header",
            "view=modifyGroup", null, null);
        Assertions.assertNotNull(url, "Lien de modification introuvable pour le groupe affiche " + display);
        Integer id = FormsNonRegSupport.intParam(url, "id_group");
        Assertions.assertNotNull(id, "Lien de modification du groupe affiche " + display + " sans id_group : " + url);
        return id;
    }

    private static List<String> alerts(Page page) {
        return page.locator(".alert:visible").allInnerTexts();
    }

    @Test
    @DisplayName("Creer un groupe (auto-provisionnement formulaire + etape)")
    void standaloneCreateGroup() {
        FormsContext ctx = newLoggedInContext();
        try {
            CreateFormMacroTest.run(ctx, FormDataSet.defaults());
            CreateStepMacroTest.run(ctx, StepDataSet.finalStep("Etape unique"));
            run(ctx, GroupDataSet.defaults());
        } finally {
            FormsNonRegSupport.cleanup(ctx);
        }
    }

    @Test
    @DisplayName("Creer un groupe repetable de 2 a 4 iterations, bornes relues")
    void standaloneCreateGroupRepeatable() {
        FormsContext ctx = newLoggedInContext();
        try {
            CreateFormMacroTest.run(ctx, FormDataSet.defaults());
            CreateStepMacroTest.run(ctx, StepDataSet.finalStep("Etape unique"));
            run(ctx, GroupDataSet.repeatable("Personnes", 2, 4));
        } finally {
            FormsNonRegSupport.cleanup(ctx);
        }
    }
}
