package fr.paris.lutece.e2e.tests.macro.forms;

import fr.paris.lutece.e2e.tests.macro.Evidence;
import fr.paris.lutece.e2e.tests.macro.FormsContext;
import fr.paris.lutece.e2e.tests.macro.FormsNonRegSupport;
import fr.paris.lutece.e2e.tests.macro.MacroSupport;
import fr.paris.lutece.e2e.tests.macro.MacroTest;
import fr.paris.lutece.e2e.tests.suites.SkipIsFailureExtension;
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

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Brique macro : ouvrir un formulaire publie en front-office pour une <b>nouvelle saisie</b>, par le lien du
 * formulaire dans la liste FO des formulaires ({@code Portal.jsp?page=forms&view=listForm}).
 *
 * <p>Ce lien ({@code list_forms.html}) porte {@code view=stepView&id_form=F&init=true} : {@code init=true} fait
 * repartir la session XPage d'une reponse neuve. Sans lui ({@link OpenFormFOMacroTest}), la session garde l'arbre de
 * l'etape et les iterations deja chargees : releve du 2026-12-08, apres l'ajout d'une case au groupe et d'une
 * troisieme iteration, l'ouverture sans {@code init} rend toujours trois iterations et aucune case ; avec
 * {@code init}, la case et le minimum de deux iterations. Le lien est lu dans le DOM, filtre par son parametre
 * {@code id_form} parse, et suivi tel quel ; absent, ou sans {@code init=true}, la brique echoue.</p>
 *
 * <p>Effet prouve : la page rendue reflete la structure <b>actuelle</b> du formulaire, relue en back-office juste
 * avant l'ouverture. L'ensemble des blocs {@code .display_field_<question>_<iteration>} du {@code form#form-validate}
 * doit egaler exactement celui attendu : chaque question de l'etape initiale, iteration 0 hors groupe, iterations 0
 * a min-1 dans un groupe (borne relue sur l'ecran du groupe). L'etape affichee ({@code id_step}) doit etre l'etape
 * badgee « Initiale », et {@code id_form} le formulaire du contexte. Cette preuve distingue les deux defauts d'une
 * session reprise : une question ajoutee absente, et des iterations en trop. Un formulaire vierge n'est pas asserte : la
 * saisie n'est pas conservee par la session meme sans {@code init} (meme releve), le controle ne distinguerait rien.</p>
 *
 * <p>Lit : {@code ctx.formId}, {@code ctx.groups} (id d'affichage vers {@code id_group}) ; en back-office, les etapes et
 * leurs badges, les composants de l'etape initiale et les bornes de ses groupes. Ecrit : rien (laisse la page sur
 * l'etape initiale du formulaire, pour les briques FO suivantes). Groupes imbriques et groupe de minimum 0 : non
 * releves en FO, echec explicite.</p>
 */
@Epic("Forms")
@Feature("Front Office")
@Story("Ouvrir le formulaire en front-office pour une nouvelle saisie")
@Tag("macro")
@Tag("forms")
@Tag("brick")
// Le standalone traverse PublishFormMacroTest et OpenFormFOMacroTest, qui gardent des Assumptions : un saut y est un echec.
@ExtendWith(SkipIsFailureExtension.class)
public class OpenFormNewEntryFOMacroTest extends MacroTest {

    private static final String FO_FORM = "form#form-validate";

    private static final Pattern BLOCK = Pattern.compile("^display_field_(\\d+)_(\\d+)$");

    /**
     * Structure attendue a l'ouverture : etape initiale et blocs {@code question -> iterations}.
     *
     * @param stepId id de l'etape badgee « Initiale »
     * @param blocks pour chaque question de l'etape, ses iterations rendues a l'ouverture
     */
    public record Expected(int stepId, Map<Integer, Set<Integer>> blocks) {
    }

    @Step("Ouvrir le formulaire en front-office pour une nouvelle saisie (lien de la liste des formulaires)")
    public static void run(@Param(excluded = true, mode = Parameter.Mode.HIDDEN) FormsContext ctx) {
        Expected expected = expected(ctx);
        followFormsListLink(ctx);
        verifyBlocks(ctx, expected);
    }

    /**
     * Relit en back-office la structure que le FO doit rendre a une nouvelle saisie. Navigue en back-office : a appeler
     * avant l'ouverture FO.
     *
     * @param ctx contexte dont le formulaire est publie
     * @return etape initiale et blocs attendus
     */
    public static Expected expected(FormsContext ctx) {
        Assertions.assertTrue(ctx.formId > 0, "Un formulaire doit exister (ctx.formId) avant l'ouverture en front-office");
        List<Integer> initial = new ArrayList<>();
        for (int stepId : FormsNonRegSupport.stepsOfForm(ctx).keySet()) {
            if (FormsNonRegSupport.stepBadges(ctx, stepId).contains("Initiale")) {
                initial.add(stepId);
            }
        }
        Assertions.assertEquals(1, initial.size(), "Une seule etape badgee « Initiale » attendue pour le formulaire "
            + ctx.formId + " : " + initial);
        int stepId = initial.get(0);

        List<FormsNonRegSupport.Composite> composites = FormsNonRegSupport.compositesOfStep(ctx, stepId);
        Map<Integer, Integer> iterationsByGroupDisplay = new TreeMap<>();
        for (FormsNonRegSupport.Composite composite : composites) {
            if (composite.group()) {
                Assertions.assertEquals(0, composite.parent(), "Groupe imbrique (affichage " + composite.display()
                    + ") : rendu FO non releve, brique non applicable");
                FormsContext.GroupRef group = ctx.groups.stream().filter(g -> g.id == composite.display()).findFirst()
                    .orElseThrow(() -> new AssertionError("Groupe d'affichage " + composite.display()
                        + " absent de ctx.groups : id_group inconnu"));
                String bounds = FormsNonRegSupport.groupIterations(ctx, stepId, group.groupId);
                int min = Integer.parseInt(bounds.substring(0, bounds.indexOf("..")));
                Assertions.assertTrue(min >= 1, "Groupe '" + group.title + "' de minimum " + min
                    + " : rendu FO non releve, brique non applicable");
                iterationsByGroupDisplay.put(composite.display(), min);
            }
        }
        Map<Integer, Set<Integer>> blocks = new TreeMap<>();
        for (FormsNonRegSupport.Composite composite : composites) {
            if (!composite.group()) {
                int count = composite.parent() == 0 ? 1 : iterationsByGroupDisplay.getOrDefault(composite.parent(), -1);
                Assertions.assertTrue(count > 0, "Question " + composite.id() + " rangee sous un parent d'affichage "
                    + composite.parent() + " qui n'est pas un groupe de l'etape");
                Set<Integer> iterations = new TreeSet<>();
                for (int k = 0; k < count; k++) {
                    iterations.add(k);
                }
                blocks.put(composite.id(), iterations);
            }
        }
        Assertions.assertFalse(blocks.isEmpty(), "L'etape initiale " + stepId + " n'a aucune question : rien a rendre");
        return new Expected(stepId, blocks);
    }

    /** Suit, depuis la liste FO des formulaires, le lien du formulaire du contexte, qui doit porter {@code init=true}. */
    private static void followFormsListLink(FormsContext ctx) {
        MacroSupport.navigate(ctx, "/jsp/site/Portal.jsp?page=forms&view=listForm");
        @SuppressWarnings("unchecked")
        List<String> hrefs = (List<String>) ctx.page.locator("a[href*='view=stepView']").evaluateAll(
            "els => [...new Set(els.map(e => e.getAttribute('href')))]");
        List<String> links = hrefs.stream()
            .filter(h -> Integer.valueOf(ctx.formId).equals(FormsNonRegSupport.intParam(h, "id_form"))).toList();
        Assertions.assertEquals(1, links.size(), "Un seul lien vers le formulaire " + ctx.formId
            + " attendu dans la liste FO des formulaires (publie ?) : " + hrefs);
        String href = links.get(0);
        Assertions.assertEquals(List.of("true"), params(href, "init"),
            "Le lien de la liste FO doit demarrer une nouvelle saisie (init=true) : " + href);
        String relative = href.startsWith(ctx.baseUrl) ? href.substring(ctx.baseUrl.length()) : href;
        MacroSupport.navigate(ctx, relative.startsWith("/") ? relative : "/" + relative);
        MacroSupport.exigerPresent(ctx.page.locator(FO_FORM), "Le formulaire FO doit etre affiche (url " + ctx.page.url() + ")");
    }

    /**
     * Verifie que la page FO courante rend exactement la structure attendue : formulaire et etape, puis blocs
     * question / iteration.
     *
     * @param ctx      contexte, page sur le formulaire FO
     * @param expected structure relue par {@link #expected}
     */
    public static void verifyBlocks(FormsContext ctx, Expected expected) {
        MacroSupport.exigerPresent(ctx.page.locator(FO_FORM), "Le formulaire FO doit etre affiche (url " + ctx.page.url() + ")");
        Assertions.assertEquals(String.valueOf(ctx.formId), ctx.page.locator(FO_FORM + " input[name='id_form']").first().inputValue(),
            "Le formulaire FO affiche doit etre celui du contexte");
        Assertions.assertEquals(String.valueOf(expected.stepId()), ctx.page.locator(FO_FORM + " input[name='id_step']").first().inputValue(),
            "Une nouvelle saisie doit s'ouvrir sur l'etape initiale");
        @SuppressWarnings("unchecked")
        List<String> classes = (List<String>) ctx.page.locator(FO_FORM + " [class*='display_field_']").evaluateAll(
            "els => els.flatMap(e => [...e.classList])");
        Map<Integer, Set<Integer>> rendered = new TreeMap<>();
        for (String css : classes) {
            Matcher m = BLOCK.matcher(css);
            if (m.matches()) {
                rendered.computeIfAbsent(Integer.parseInt(m.group(1)), k -> new TreeSet<>()).add(Integer.parseInt(m.group(2)));
            }
        }
        Evidence.texte("Blocs question -> iterations : attendus (structure BO) / rendus (FO)",
            "attendus : " + expected.blocks() + "\nrendus   : " + rendered + "\nurl : " + ctx.page.url());
        Evidence.capture(ctx.page, "Formulaire FO ouvert pour une nouvelle saisie");
        Assertions.assertEquals(expected.blocks(), rendered, "Blocs question -> iterations rendus en FO : la page doit "
            + "refleter la structure actuelle du formulaire, chaque groupe a son minimum");
    }

    /** Valeurs decodees du parametre {@code key} de la requete d'un href. */
    private static List<String> params(String href, String key) {
        List<String> values = new ArrayList<>();
        int q = href.indexOf('?');
        if (q < 0) {
            return values;
        }
        String query = href.substring(q + 1);
        int hash = query.indexOf('#');
        if (hash >= 0) {
            query = query.substring(0, hash);
        }
        for (String pair : query.split("&")) {
            int eq = pair.indexOf('=');
            String name = URLDecoder.decode(eq < 0 ? pair : pair.substring(0, eq), StandardCharsets.UTF_8);
            if (name.equals(key)) {
                values.add(eq < 0 ? "" : URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8));
            }
        }
        return values;
    }

    @Test
    @DisplayName("Ouvrir en nouvelle saisie un formulaire modifie apres une premiere ouverture : case ajoutee rendue, "
        + "groupe revenu a son minimum")
    void standaloneOpenFormNewEntryFO() {
        FormsContext ctx = newLoggedInContext();
        try {
            IterationFormProvisioning.form(ctx, false);
            // Session FO chargee, une iteration ajoutee : 3 blocs « Personnes » en session.
            OpenFormFOMacroTest.run(ctx);
            AddIterationFOMacroTest.run(ctx);
            // Question ajoutee au groupe apres cette premiere ouverture.
            IterationFormProvisioning.addAllergie(ctx, false);
            run(ctx);
        } finally {
            FormsNonRegSupport.cleanup(ctx);
        }
    }
}
