package fr.paris.lutece.e2e.tests.macro.forms;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import fr.paris.lutece.e2e.tests.macro.Evidence;
import fr.paris.lutece.e2e.tests.macro.FormsContext;
import fr.paris.lutece.e2e.tests.macro.FormsExportSupport;
import fr.paris.lutece.e2e.tests.macro.FormsNonRegSupport;
import fr.paris.lutece.e2e.tests.macro.MacroSupport;
import fr.paris.lutece.e2e.tests.macro.MacroTest;
import fr.paris.lutece.e2e.tests.suites.SkipIsFailureExtension;
import fr.paris.lutece.e2e.tests.macro.data.ExportDataSet;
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

import java.util.List;
import java.util.Set;

/**
 * Brique negative : la multivue refuse l'export quand le filtre formulaire de la session ne designe aucun formulaire.
 *
 * <p>Regle lue dans le JspBean, pas dans le libelle : {@code MultiviewFormsJspBean.doExportResponses}
 * ({@code MultiviewFormsJspBean.java:372-386}) refuse quand le filtre formulaire <b>de la session</b>
 * ({@code _listFormFilterDisplay}) est absent ou vaut {@code -1} (« Tous les formulaires »), avec le message
 * {@code forms.export.error.filter}. Le gabarit ({@code forms_multiview.html}) desactive le menu {@code #btn_export}
 * dans ce cas : le refus serveur n'est donc atteignable que lorsque la page affichee et la session divergent.</p>
 *
 * <p>Chemin reel, celui d'un gestionnaire a deux onglets : onglet A, multivue
 * filtree sur le formulaire du contexte, menu « Exporter » actif ; onglet B, meme session, multivue sur
 * {@code id_form=-1} (precondition exigee : le filtre rendu par le serveur y vaut {@code -1}, et le gabarit y refuse
 * deja l'export : menu desactive, message en titre) ; retour dans A, clic sur l'entree du format. Le serveur lit le
 * filtre de session pose par B et refuse.</p>
 *
 * <p>Effet prouve : le message exact dans {@code #messages_errors_div.alert-danger}, la ou la multivue le rend, aucune
 * alerte d'acceptation, et aucun fichier nouveau dans « Mes demandes de fichiers » (ensembles de {@code file_id}
 * egaux). Pourquoi ces deux preuves : ce JspBean affiche son message d'acceptation meme quand il ne genere rien, seul
 * l'ensemble des fichiers atteste l'absence d'effet.</p>
 *
 * <p>Lit : {@code ctx.formId} (au moins une reponse listee). Ecrit : rien.</p>
 */
@Epic("Forms")
@Feature("Export")
@Story("Refuser l'export sans formulaire choisi")
@Tag("macro")
@Tag("forms")
@Tag("brick")
// Un saut d'une brique amont (Publish, OpenFormFO, ValidateSummary gardent des Assumptions) est un echec du standalone.
@ExtendWith(SkipIsFailureExtension.class)
public class RefuseExportWithoutFormFilterMacroTest extends MacroTest {

    @Step("Refuser l'export {data.format} quand la session ne filtre plus sur un formulaire")
    public static void run(@Param(excluded = true, mode = Parameter.Mode.HIDDEN) FormsContext ctx, ExportDataSet data) {
        Assertions.assertTrue(ctx.formId > 0, "Un formulaire doit exister (ctx.formId)");
        String formatCode = "PDF".equals(data.format()) ? ExportResponsesMacroTest.PDF_FORMAT : ExportResponsesCsvMacroTest.CSV_FORMAT;
        Page page = ctx.page;
        Set<Integer> before = FormsExportSupport.fileIds(ctx);

        // Onglet A : filtre sur le formulaire, le menu est actif.
        Assertions.assertFalse(FormsNonRegSupport.multiviewResponseIds(ctx).isEmpty(),
            "La multivue du formulaire " + ctx.formId + " doit lister au moins une reponse");
        Locator menu = page.locator("#btn_export");
        MacroSupport.exigerVisible(menu, "La multivue doit afficher le menu « Exporter » (#btn_export)");
        Assertions.assertTrue(menu.isEnabled(), "Le menu « Exporter » doit etre actif quand le formulaire " + ctx.formId + " est filtre");

        // Onglet B, meme session : aucun formulaire choisi.
        Page other = page.context().newPage();
        try {
            other.navigate(ctx.baseUrl + MacroSupport.FORMS + "MultiviewForms.jsp?current_selected_panel=forms&id_form=-1");
            MacroSupport.exigerPresent(other.locator("form#searchForm"), "La multivue doit etre affichee dans le second onglet (url "
                + other.url() + ")");
            Assertions.assertEquals("-1", other.locator("form#searchForm select#id_form").inputValue(),
                "Precondition du refus : le filtre de session ne designe aucun formulaire");
            verifyRefusedOnPage(other, formatCode);
        } finally {
            other.close();
        }

        // Retour dans A : la demande part avec le filtre de session pose par B.
        menu.click();
        Locator entry = page.locator("#btn_export-content button[data-format-export='" + formatCode + "']");
        MacroSupport.exigerVisible(entry, "L'onglet A doit encore proposer l'entree " + formatCode);
        entry.click();
        page.waitForLoadState();
        verifyRefused(ctx, before);
    }

    /**
     * Apres la demande : message du refus dans {@code #messages_errors_div}, pas d'acceptation, aucun fichier nouveau.
     */
    public static void verifyRefused(FormsContext ctx, Set<Integer> before) {
        Page page = ctx.page;
        Locator errors = page.locator("#messages_errors_div.alert-danger li");
        MacroSupport.exigerVisible(errors, "Le refus doit s'afficher dans #messages_errors_div (url " + page.url()
            + ", alertes : " + page.locator(".alert:visible").allInnerTexts() + ")");
        Evidence.capture(page, "Multivue : export refuse, filtre de session sans formulaire");
        Assertions.assertEquals(List.of(FormsExportSupport.NO_FORM_FILTER_MESSAGE),
            errors.allInnerTexts().stream().map(t -> t.replaceAll("\\s+", " ").trim()).toList(),
            "Message du refus rendu par la multivue");
        Assertions.assertEquals(0, page.locator(".alert-success:visible").count(),
            "Aucune acceptation ne doit etre affichee : " + page.locator(".alert-success").allInnerTexts());
        Assertions.assertEquals(before, FormsExportSupport.fileIds(ctx), "Aucun fichier d'export ne doit avoir ete produit");
    }

    /** Sur la multivue affichee : menu « Exporter » desactive, message du refus en titre, entree du format invisible. */
    public static void verifyRefusedOnPage(Page page, String formatCode) {
        Locator menu = page.locator("#btn_export");
        MacroSupport.exigerVisible(menu, "La multivue doit afficher le menu « Exporter » (#btn_export)");
        Evidence.capture(page, "Multivue sans formulaire choisi : menu d'export desactive");
        Assertions.assertFalse(menu.isEnabled(), "Le menu « Exporter » doit etre desactive sans formulaire choisi");
        Assertions.assertEquals(FormsExportSupport.NO_FORM_FILTER_MESSAGE, menu.getAttribute("title"),
            "Message du refus, rendu en titre du menu « Exporter »");
        Assertions.assertFalse(page.locator("#btn_export-content button[data-format-export='" + formatCode + "']").isVisible(),
            "L'entree " + formatCode + " ne doit pas etre accessible sans formulaire choisi");
    }

    @Test
    @DisplayName("Second onglet sans formulaire choisi : export CSV de la multivue filtree refuse, aucun fichier produit")
    void standaloneRefuseExportWithoutFormFilter() {
        FormsContext ctx = newLoggedInContext();
        try {
            // Provisionnement partage, sans FillFieldFO ni ses Assumptions.
            IterationFormProvisioning.form(ctx, false);
            IterationFormProvisioning.submitDefault(ctx);
            run(ctx, ExportDataSet.csv());
        } finally {
            FormsNonRegSupport.cleanup(ctx);
        }
    }
}
