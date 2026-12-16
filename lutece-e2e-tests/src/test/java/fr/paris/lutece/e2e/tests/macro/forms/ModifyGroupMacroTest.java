package fr.paris.lutece.e2e.tests.macro.forms;

import fr.paris.lutece.e2e.tests.macro.FormsContext;
import fr.paris.lutece.e2e.tests.macro.FormsNonRegSupport;
import fr.paris.lutece.e2e.tests.macro.MacroTest;
import fr.paris.lutece.e2e.tests.macro.data.FormDataSet;
import fr.paris.lutece.e2e.tests.macro.data.GroupDataSet;
import fr.paris.lutece.e2e.tests.macro.data.GroupModifyDataSet;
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

import java.util.Map;

/**
 * Brique macro : modifier un groupe, son titre et/ou ses bornes d'iteration.
 *
 * <p>Chemin reel : bouton « modifier » de la carte du groupe ({@code #btn-modify-group-D} ; depuis LUT-33722, lien de
 * l'en-tete de la carte {@code #group-D}, {@code FormsNonRegSupport.actionUrl}), qui ouvre en iframe
 * l'url de son {@code data-lutece-load-content-url} ({@code view=modifyGroup&id_step=S&id_group=G}) : champ
 * {@code #group-title}, accordeon d'iteration ouvert d'office ({@code #iterationMin}, {@code #iterationMax}), bouton
 * {@code action_modifyGroup}.</p>
 *
 * <p>Effet prouve sur l'etat persiste, pas sur le toast « Groupe modifié » : la liste des questions de l'etape garde
 * les memes cartes de groupe, la carte {@code #group-D} porte le titre attendu (nouveau, ou inchange) ; les bornes
 * sont toujours relues sur l'ecran de modification du groupe et doivent valoir celles du jeu, ou rester celles du
 * contexte si le jeu ne les change pas (un renommage ne doit pas les toucher). La modification
 * passe par la meme validation que la creation ({@code AbstractFormQuestionJspBean.java:487}).</p>
 *
 * <p>Lit et ecrit : {@code ctx.groups[].title}, {@code iterationMin}, {@code iterationMax} ; lit {@code groupId} (le
 * resout s'il manque).</p>
 */
@Epic("Forms")
@Feature("Groupes")
@Story("Modifier un groupe")
@Tag("macro")
@Tag("forms")
@Tag("brick")
@Tag("nonreg")
public class ModifyGroupMacroTest extends MacroTest {

    @Step("Modifier le groupe {data.groupIndex}")
    public static void run(@Param(excluded = true, mode = Parameter.Mode.HIDDEN) FormsContext ctx, GroupModifyDataSet data) {
        FormsContext.GroupRef group = ctx.groups.get(data.groupIndex());
        Assertions.assertTrue(data.newTitle() != null || data.changesIterations(),
            "Le jeu de modification du groupe ne change rien : titre ou bornes d'iteration attendus");
        String title = data.newTitle() == null ? group.title : data.newTitle() + " " + ctx.runSuffix;
        int min = data.iterationMin() == null ? group.iterationMin : data.iterationMin();
        int max = data.iterationMax() == null ? group.iterationMax : data.iterationMax();
        Map<Integer, String> before = FormsNonRegSupport.groupsOfStep(ctx, group.stepId);
        Assertions.assertTrue(before.containsKey(group.id), "Le groupe " + group.id + " doit etre liste : " + before);

        // bouton d'offcanvas #btn-modify-group-<id_display> jusqu'a forms 14144a46, lien de l'en-tete de la carte
        // #group-<id_display> depuis LUT-33722 (la carte contient aussi les groupes enfants : en-tete seul)
        String url = FormsNonRegSupport.actionUrl(ctx, "#btn-modify-group-" + group.id + ", #group-" + group.id + " > .card-header",
            "view=modifyGroup", null, null);
        Assertions.assertNotNull(url, "Bouton de modification introuvable pour le groupe " + group.id);
        Integer groupId = FormsNonRegSupport.intParam(url, "id_group");
        Assertions.assertNotNull(groupId, "Lien de modification du groupe " + group.id + " sans id_group : " + url);
        Assertions.assertTrue(group.groupId <= 0 || group.groupId == groupId,
            "Le lien de modification de la carte " + group.id + " doit viser le groupe " + group.groupId + " : " + url);
        group.groupId = groupId;
        FormsNonRegSupport.follow(ctx, url);
        if (data.newTitle() != null) {
            ctx.page.locator("#group-title").fill(title);
        }
        if (data.changesIterations()) {
            CreateGroupMacroTest.fillIterations(ctx.page, min, max);
        }
        ctx.page.locator("button[name='action_modifyGroup']").click();
        ctx.page.waitForLoadState();

        Map<Integer, String> after = FormsNonRegSupport.groupsOfStep(ctx, group.stepId);
        Assertions.assertEquals(before.keySet(), after.keySet(), "La modification ne doit ni creer ni supprimer de groupe");
        Assertions.assertEquals(title, after.get(group.id), "Titre relu du groupe " + group.id);
        group.title = title;
        // Bornes relues dans tous les cas : un simple renommage doit les laisser inchangees.
        CreateGroupMacroTest.verifyIterations(ctx, group, min, max);
    }

    @Test
    @DisplayName("Renommer un groupe")
    void standaloneModifyGroup() {
        FormsContext ctx = newLoggedInContext();
        try {
            CreateFormMacroTest.run(ctx, FormDataSet.defaults());
            CreateStepMacroTest.run(ctx, StepDataSet.finalStep("Etape unique"));
            CreateGroupMacroTest.run(ctx, GroupDataSet.of("Groupe source"));
            run(ctx, GroupModifyDataSet.of(0, "Groupe renomme"));
        } finally {
            FormsNonRegSupport.cleanup(ctx);
        }
    }

    @Test
    @DisplayName("Passer le minimum d'iterations d'un groupe repetable de 1 a 2, bornes relues")
    void standaloneModifyGroupIterations() {
        FormsContext ctx = newLoggedInContext();
        try {
            CreateFormMacroTest.run(ctx, FormDataSet.defaults());
            CreateStepMacroTest.run(ctx, StepDataSet.finalStep("Etape unique"));
            CreateGroupMacroTest.run(ctx, GroupDataSet.repeatable("Personnes", 1, 4));
            run(ctx, GroupModifyDataSet.iterations(0, 2, 4));
        } finally {
            FormsNonRegSupport.cleanup(ctx);
        }
    }
}
