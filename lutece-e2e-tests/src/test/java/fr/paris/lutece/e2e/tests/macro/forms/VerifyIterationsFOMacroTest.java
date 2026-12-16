package fr.paris.lutece.e2e.tests.macro.forms;

import fr.paris.lutece.e2e.tests.macro.Evidence;
import fr.paris.lutece.e2e.tests.macro.FormsContext;
import fr.paris.lutece.e2e.tests.macro.FormsNonRegSupport;
import fr.paris.lutece.e2e.tests.macro.MacroSupport;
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

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Brique de verification FO : nombre d'iterations d'un groupe repetable et controles proposes.
 *
 * <p>Lu sur la page front office courante (formulaire {@code form#form-validate} affiche), sans renavigation : le
 * nombre d'iterations vit dans la session de l'usager, et c'est lui qu'on constate. Chaque iteration est un
 * {@code fieldset#fieldset-group_<groupId>_<k>} (k a partir de 0) ; legende = titre du groupe, puis « titre (k+1) ».
 * Ajout : {@code button[name=action_addIteration]} d'id {@code group_add_<groupId>_<k>} et de valeur = id d'affichage
 * du groupe, seulement dans la derniere iteration ({@code CompositeGroupDisplay.isIterable}). Retrait :
 * {@code button[name=action_removeIteration]} de valeur {@code <groupId>_<k>}, dans chaque iteration tant que leur
 * nombre depasse le minimum ({@code CompositeGroupDisplay.java:437}). Les libelles des boutons sont vides
 * ({@code .btn-label}) : ils sont vises par nom et id, jamais par libelle.</p>
 *
 * <p>Effet prouve : nombre exact d'iterations, indices contigus, legendes exactes, et presence ou absence exacte de
 * chaque controle. Pourquoi : l'ouverture au minimum et les refus aux bornes sont silencieux, seul cet etat les
 * atteste.</p>
 *
 * <p>Lit : {@code ctx.groups[].groupId}, {@code id}, {@code title}. Ecrit : rien.</p>
 */
@Epic("Forms")
@Feature("Front Office")
@Story("Verifier les iterations d'un groupe repetable")
@Tag("macro")
@Tag("forms")
@Tag("brick")
// Un saut d'une brique amont (Publish, OpenFormFO, ValidateSummary gardent des Assumptions) est un echec du standalone.
@ExtendWith(SkipIsFailureExtension.class)
public class VerifyIterationsFOMacroTest extends MacroTest {

    /** Iterations du groupe : id du fieldset, legende, boutons d'ajout et de retrait (id=valeur). */
    private static final String ITERATIONS_JS = "g => [...document.querySelectorAll(\"form#form-validate fieldset[id^='fieldset-group_\" + g + \"_']\")]"
        + ".filter(f => /^fieldset-group_[0-9]+_[0-9]+$/.test(f.id) && f.id.startsWith('fieldset-group_' + g + '_'))"
        + ".map(f => ({ id: f.id,"
        + "  legend: ((f.querySelector(':scope > legend') || {}).textContent || '').replace(/\\s+/g, ' ').trim(),"
        + "  add: [...f.querySelectorAll(\"button[name='action_addIteration']\")].map(b => b.id + '=' + b.value),"
        + "  remove: [...f.querySelectorAll(\"button[name='action_removeIteration']\")].map(b => b.id + '=' + b.value) }))";

    @Step("Verifier les iterations du groupe {data.groupIndex} en front office")
    public static void run(@Param(excluded = true, mode = Parameter.Mode.HIDDEN) FormsContext ctx, IterationStateDataSet data) {
        FormsContext.GroupRef group = ctx.groups.get(data.groupIndex());
        Assertions.assertTrue(group.groupId > 0, "L'id technique du groupe '" + group.title + "' doit etre resolu (CreateGroup)");
        MacroSupport.exigerPresent(ctx.page.locator("form#form-validate fieldset[id^='fieldset-group_" + group.groupId + "_']"),
            "Le formulaire FO doit afficher le groupe " + group.groupId + " (url " + ctx.page.url() + ")");

        List<Map<String, Object>> iterations = read(ctx, group.groupId);
        Evidence.texte("Iterations FO du groupe " + group.groupId, iterations.toString());

        int n = data.expectedIterations();
        Assertions.assertEquals(n, iterations.size(), "Nombre d'iterations du groupe '" + group.title + "' : " + iterations);
        List<String> expectedIds = new ArrayList<>();
        List<String> expectedLegends = new ArrayList<>();
        for (int k = 0; k < n; k++) {
            expectedIds.add("fieldset-group_" + group.groupId + "_" + k);
            expectedLegends.add(k == 0 ? group.title : group.title + " (" + (k + 1) + ")");
        }
        Assertions.assertEquals(expectedIds, iterations.stream().map(i -> i.get("id")).toList(), "Iterations contigues attendues");
        Assertions.assertEquals(expectedLegends, iterations.stream().map(i -> i.get("legend")).toList(), "Legendes des iterations");

        for (int k = 0; k < n; k++) {
            Map<String, Object> iteration = iterations.get(k);
            List<String> add = strings(iteration.get("add"));
            List<String> remove = strings(iteration.get("remove"));
            List<String> expectedAdd = data.canAdd() && k == n - 1
                ? List.of("group_add_" + group.groupId + "_" + k + "=" + group.id) : List.of();
            List<String> expectedRemove = data.canRemove()
                ? List.of("group_remove_" + group.groupId + "_" + k + "=" + group.groupId + "_" + k) : List.of();
            Assertions.assertEquals(expectedAdd, add, "Bouton d'ajout de l'iteration " + (k + 1) + " (id=valeur)");
            Assertions.assertEquals(expectedRemove, remove, "Bouton de retrait de l'iteration " + (k + 1) + " (id=valeur)");
        }
    }

    /** Iterations du groupe lues sur la page courante, dans l'ordre du document. */
    @SuppressWarnings("unchecked")
    static List<Map<String, Object>> read(FormsContext ctx, int groupId) {
        return (List<Map<String, Object>>) ctx.page.evaluate(ITERATIONS_JS, String.valueOf(groupId));
    }

    @SuppressWarnings("unchecked")
    private static List<String> strings(Object list) {
        return (List<String>) list;
    }

    @Test
    @DisplayName("FO : groupe de 2 a 4 iterations ouvert au minimum, puis 3 iterations apres un ajout")
    void standaloneVerifyIterationsFO() {
        FormsContext ctx = newLoggedInContext();
        try {
            IterationFormProvisioning.form(ctx, false);
            OpenFormFOMacroTest.run(ctx);
            run(ctx, IterationStateDataSet.of(2, true, false));
            AddIterationFOMacroTest.run(ctx);
            run(ctx, IterationStateDataSet.of(3, true, true));
        } finally {
            FormsNonRegSupport.cleanup(ctx);
        }
    }
}
