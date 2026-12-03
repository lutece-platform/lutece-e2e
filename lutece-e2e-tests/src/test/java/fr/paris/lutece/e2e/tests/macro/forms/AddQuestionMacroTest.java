package fr.paris.lutece.e2e.tests.macro.forms;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import fr.paris.lutece.e2e.tests.macro.FormsContext;
import fr.paris.lutece.e2e.tests.macro.MacroSupport;
import fr.paris.lutece.e2e.tests.macro.MacroTest;
import fr.paris.lutece.e2e.tests.macro.data.QuestionDataSet;
import io.qameta.allure.Param;
import io.qameta.allure.model.Parameter;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Step;
import io.qameta.allure.Story;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Tag;

/**
 * Moteur générique d'ajout de question (PAS un test en soi : aucune méthode {@code @Test}).
 *
 * <p>Chaque type de question a sa propre brique {@code AddQuestion<Type>MacroTest} qui délègue ici.
 * Lit : {@code ctx.formId}, {@code ctx.steps}. Écrit : ajoute un {@link FormsContext.QuestionRef}
 * à {@code ctx.questions}. Le type et les options viennent du {@link QuestionDataSet}.</p>
 */
@Epic("Forms")
@Feature("Questions")
@Story("Ajouter une question")
@Tag("macro")
@Tag("forms")
@Tag("brick")
public class AddQuestionMacroTest extends MacroTest {

    /** Ajout strict : échoue (assertion) si la question ne peut pas être créée. */
    @Step("Ajouter une question")
    public static void run(@Param(excluded = true, mode = Parameter.Mode.HIDDEN) FormsContext ctx, QuestionDataSet data) {
        doAdd(ctx, data);
    }

    /**
     * Ajout tolérant : tente l'ajout et retourne {@code true} s'il aboutit, {@code false} sinon
     * (sans lever). Utilisé par les briques de types "exotiques" qui exigent parfois une config
     * externe (session, créneau, géoloc, attribut MyLutece…) et s'ignorent proprement via
     * {@code Assumptions} plutôt que d'échouer.
     */
    public static boolean tryAdd(@Param(excluded = true, mode = Parameter.Mode.HIDDEN) FormsContext ctx, QuestionDataSet data) {
        try {
            doAdd(ctx, data);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private static void doAdd(FormsContext ctx, QuestionDataSet data) {
        Assertions.assertTrue(ctx.formId > 0 && !ctx.steps.isEmpty(),
            "Un formulaire et au moins une etape doivent exister avant d'ajouter une question");

        FormsContext.StepRef step = data.stepIndex() != null ? ctx.steps.get(data.stepIndex()) : ctx.steps.get(0);
        Page page = ctx.page;

        MacroSupport.navigate(ctx, MacroSupport.FORMS + "ManageQuestions.jsp?view=manageQuestions&id_step=" + step.id);

        java.util.List<Integer> idsAvant = questionIds(page);

        openAddQuestion(page);

        // Choix du type par le libelle du bouton
        page.getByRole(AriaRole.BUTTON,
            new Page.GetByRoleOptions().setName(data.type().buttonLabel)).first().click();
        page.waitForLoadState();

        // Titre (obligatoire pour tous les types)
        page.getByRole(AriaRole.TEXTBOX,
            new Page.GetByRoleOptions().setName("Titre *")).first().fill(data.title());

        fillTypeSpecificFields(page, data);

        // Bouton de sauvegarde non ambigu : les types a options exposent aussi
        // "Enregistrer et gerer les reponses" (action_createQuestionAndManageEntries), ce qui rend
        // le libelle "Enregistrer" ambigu en strict mode. On cible l'action canonique.
        page.locator("button[name='action_createQuestion']").click();
        page.waitForLoadState();

        Assertions.assertTrue(page.getByText(data.title()).first().isVisible(),
            "La question '" + data.title() + "' devrait etre listee apres enregistrement");

        FormsContext.QuestionRef ref = new FormsContext.QuestionRef();
        ref.title = data.title();
        ref.type = data.type().name();
        ref.stepId = step.id;
        // L'identifiant est indispensable aux briques qui travaillent sur la question elle-meme :
        // ajout de choix, controle de transition portant sur sa valeur. Il n'est expose nulle part
        // ailleurs que dans les liens de la liste, d'ou la comparaison avant / apres.
        questionIds(page).stream()
            .filter(id -> !idsAvant.contains(id))
            .findFirst()
            .ifPresent(id -> ref.id = id);
        ctx.questions.add(ref);
    }

    /**
     * Identifiants des questions presentes sur la liste de l'etape.
     *
     * @param page page de gestion des questions
     * @return les identifiants, sans doublon et dans l'ordre d'apparition
     */
    private static java.util.List<Integer> questionIds(Page page) {
        java.util.List<Integer> ids = new java.util.ArrayList<>();
        Locator liens = page.locator("a[href*='id_question=']");
        for (int i = 0; i < liens.count(); i++) {
            String href = liens.nth(i).getAttribute("href");
            if (href == null) {
                continue;
            }
            try {
                int id = Integer.parseInt(href.split("id_question=")[1].split("&")[0].split("#")[0]);
                if (!ids.contains(id)) {
                    ids.add(id);
                }
            } catch (RuntimeException ignore) {
                // href sans identifiant exploitable : sans interet pour le suivi des questions
            }
        }
        return ids;
    }

    /** Ouvre l'assistant d'ajout de question (gere le menu "Actions" pour les questions suivantes). */
    private static void openAddQuestion(Page page) {
        Locator addBtn = page.getByRole(AriaRole.BUTTON,
            new Page.GetByRoleOptions().setName("Ajouter une question"));
        if (addBtn.count() == 0 || !addBtn.first().isVisible()) {
            Locator actions = page.locator("#question-list").getByRole(AriaRole.BUTTON,
                new Locator.GetByRoleOptions().setName("Actions"));
            if (actions.count() > 0 && actions.first().isVisible()) {
                actions.first().click();
                page.waitForLoadState();
            }
            addBtn = page.getByRole(AriaRole.BUTTON,
                new Page.GetByRoleOptions().setName("Ajouter une question"));
        }
        addBtn.first().click();
        page.waitForLoadState();
    }

    private static void fillTypeSpecificFields(Page page, QuestionDataSet data) {
        switch (data.type()) {
            case TEXTAREA -> fillIfPresent(page, "#height", String.valueOf(data.height()));
            case FILE, IMAGE -> {
                fillIfPresent(page, "#file_max_size", String.valueOf(data.fileMaxSize()));
                fillIfPresent(page, "#max_files", String.valueOf(data.maxFiles()));
            }
            // Largeur de l'ecran de capture (libelle « Longueur de l'ecran de camera ») : obligatoire et numerique,
            // sans valeur par defaut ; laissee vide, la creation est refusee et la question n'est pas listee.
            case CAMERA -> fillIfPresent(page, "#width", LARGEUR_CAMERA);
            // Nom de l'attribut de session lu par la question : obligatoire (AbstractEntryTypeSession refuse un nom
            // vide) ; laisse vide, la creation est refusee et la question n'est pas listee.
            case SESSION -> fillIfPresent(page, "#value", ATTRIBUT_SESSION);
            case TERMS_OF_SERVICE -> {
                // Le type exige un texte de conditions, pose dans un editeur riche. Laisse vide,
                // l'enregistrement est refuse et la page reste sur le formulaire de creation.
                fillIfPresent(page, "#link", "Charte d'engagement");
                remplirEditeurRiche(page, "#tos", TEXTE_CONDITIONS);
            }
            default -> {
                // pas de champ additionnel obligatoire pour les autres types
            }
        }
    }

    /**
     * Largeur de l'ecran de capture d'une question camera, champ obligatoire du type.
     */
    private static final String LARGEUR_CAMERA = "640";

    /**
     * Attribut de session lu par une question session, champ obligatoire du type (exemple donne par l'ecran).
     */
    private static final String ATTRIBUT_SESSION = "FORM_USER_GUID";

    /**
     * Texte depose dans les conditions d'utilisation, faute de quoi la question est refusee.
     */
    private static final String TEXTE_CONDITIONS =
        "<p>Je m'engage a respecter les regles de la charte.</p>";

    /**
     * Script d'ecriture dans un editeur riche, avec repli sur le champ masque qu'il remplace.
     */
    private static final String EDITEUR_RICHE =
        "(el, valeur) => {"
        + " const tm = window.tinymce;"
        + " const ed = (tm && tm.get && el.id) ? tm.get(el.id) : null;"
        + " if (ed) { ed.setContent(valeur); ed.save(); return true; }"
        + " el.value = valeur;"
        + " el.dispatchEvent(new Event('change', { bubbles: true }));"
        + " return false;"
        + "}";

    /**
     * Delai laisse a l'editeur riche pour prendre en charge le champ, en millisecondes.
     */
    private static final double ATTENTE_EDITEUR_MS = 5000;

    /**
     * Depose un contenu dans un champ pris en charge par un editeur riche.
     *
     * <p>L'editeur s'initialise apres le chargement de la page. Ecrire avant qu'il ne soit pret
     * depose bien la valeur dans le champ masque, mais l'editeur la remplace ensuite par son
     * propre contenu, vide : la saisie semble faite et ne l'est pas. On attend donc qu'il ait
     * pris le champ en charge avant d'ecrire.</p>
     *
     * @param page     page de creation de la question
     * @param selecteur selecteur du champ masque
     * @param contenu  contenu a deposer
     */
    private static void remplirEditeurRiche(Page page, String selecteur, String contenu) {
        Locator champ = page.locator(selecteur);
        if (champ.count() == 0) {
            return;
        }
        String id = champ.first().getAttribute("id");
        if (id != null) {
            try {
                page.waitForFunction(
                    "id => { const tm = window.tinymce;"
                    + " const ed = (tm && tm.get) ? tm.get(id) : null;"
                    + " return !!(ed && ed.initialized); }",
                    id, new Page.WaitForFunctionOptions().setTimeout(ATTENTE_EDITEUR_MS));
            } catch (RuntimeException sansEditeur) {
                // Champ sans editeur riche sur ce build : l'ecriture directe ci-dessous suffit.
            }
        }
        champ.first().evaluate(EDITEUR_RICHE, contenu);
    }

    private static void fillIfPresent(Page page, String selector, String value) {
        Locator field = page.locator(selector);
        if (field.count() > 0 && field.first().isVisible()) {
            field.first().fill(value);
        }
    }
}
