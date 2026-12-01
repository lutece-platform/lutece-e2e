package fr.paris.lutece.e2e.pages.bo;

import com.microsoft.playwright.*;
import com.microsoft.playwright.options.*;

/**
 * Page Object pour l'edition d'un formulaire (etapes, questions, transitions, publication).
 */
public class FormsEditPage {

    private final Page page;
    private final String baseUrl;

    public FormsEditPage(Page page, String baseUrl) {
        this.page = page;
        this.baseUrl = baseUrl;
    }

    /**
     * Clique sur l'onglet Etapes.
     */
    public FormsEditPage clickStepsTab() {
        AdminTabs.tab(page, "Etapes").click();
        return this;
    }

    /**
     * Clique sur l'onglet Parametres.
     */
    public FormsEditPage clickParametersTab() {
        AdminTabs.tab(page, "Paramètres").click();
        return this;
    }

    /**
     * Ajoute une etape via la page ManageSteps (navigation directe).
     */
    public FormsEditPage addStep(String formId, String title, boolean isFinal) {
        page.navigate(baseUrl + "/jsp/admin/plugins/forms/ManageSteps.jsp?view=createStep&id_form=" + formId);
        page.waitForLoadState();
        page.locator("#step-title").click();
        page.locator("#step-title").fill(title);
        if (isFinal) {
            page.getByRole(AriaRole.CHECKBOX,
                new Page.GetByRoleOptions().setName("Finale")).check();
        } else {
            // Une etape "Finale" ne peut porter aucune transition sortante. La case "Finale" est
            // pre-cochee pour la 1re etape (formulaire mono-etape par defaut) : la decocher demarre un
            // formulaire multi-etapes (doCreateStep respecte la case depuis plugin-forms 4.0.2 ; avant,
            // la 1re etape etait forcee finale). On la decoche explicitement pour les etapes non finales.
            page.getByRole(AriaRole.CHECKBOX,
                new Page.GetByRoleOptions().setName("Finale")).uncheck();
        }
        page.getByRole(AriaRole.BUTTON,
            new Page.GetByRoleOptions().setName("OK")).click();
        return this;
    }

    /**
     * Navigue vers la page de gestion des questions d'une etape.
     * Extrait l'id_step depuis le lien a.searchable contenant le nom de l'etape,
     * puis navigue vers ManageQuestions.jsp?view=manageQuestions&id_step=...
     */
    public FormsEditPage navigateToStepQuestions(String formId, String stepName) {
        page.navigate(baseUrl + "/jsp/admin/plugins/forms/ManageSteps.jsp?view=manageSteps&id_form=" + formId);
        page.waitForLoadState();
        Locator stepLink = page.locator("a.searchable",
            new Page.LocatorOptions().setHasText(stepName)).last();
        String href = stepLink.getAttribute("href");
        String stepId = href.split("id_step=")[1].split("&")[0];
        page.navigate(baseUrl + "/jsp/admin/plugins/forms/ManageQuestions.jsp?view=manageQuestions&id_step=" + stepId);
        page.waitForLoadState();
        return this;
    }

    /**
     * Ouvre l'edition d'une etape par son nom (clic sur le lien du nom).
     */
    public FormsEditPage openStepEditByName(String stepName) {
        // TODO(url-refactor): confirm URL — no id_form is available here to reach the steps list,
        // and there is no confirmed direct "edit step" URL. Kept as a click.
        page.getByRole(AriaRole.LINK,
            new Page.GetByRoleOptions().setName(stepName).setExact(true)).last().click();
        return this;
    }

    /**
     * Clique sur "Modifier l'etape" (lien direct).
     */
    public FormsEditPage clickModifyStep() {
        // TODO(url-refactor): confirm URL — there is no confirmed "modify step" URL among the known
        // patterns and no id_step is available in this signature. Kept as a click.
        page.getByRole(AriaRole.LINK,
            new Page.GetByRoleOptions().setName("Modifier l'étape")).last().click();
        return this;
    }

    /**
     * Clique sur l'onglet "Liste des Questions".
     */
    public FormsEditPage clickQuestionsTab() {
        AdminTabs.tab(page, "Liste des Questions").click();
        return this;
    }

    /**
     * Clique sur l'onglet "Parametres de l'etape".
     */
    public FormsEditPage clickStepParametersTab() {
        AdminTabs.tab(page, "Paramètres de l'étape").click();
        return this;
    }

    /**
     * Ajoute une question de type texte court.
     */
    public FormsEditPage addTextQuestion(String title) {
        chooseQuestionType("Texte court", false);
        page.getByRole(AriaRole.TEXTBOX,
            new Page.GetByRoleOptions().setName("Titre *")).click();
        page.getByRole(AriaRole.TEXTBOX,
            new Page.GetByRoleOptions().setName("Titre *")).fill(title);
        page.getByRole(AriaRole.BUTTON,
            new Page.GetByRoleOptions().setName("Enregistrer")).click();
        return this;
    }

    /**
     * Ajoute une question de type nombre.
     */
    public FormsEditPage addNumberQuestion(String title) {
        chooseQuestionType("Nombre", true);
        page.getByRole(AriaRole.TEXTBOX,
            new Page.GetByRoleOptions().setName("Titre *")).click();
        page.getByRole(AriaRole.TEXTBOX,
            new Page.GetByRoleOptions().setName("Titre *")).fill(title);
        page.getByRole(AriaRole.BUTTON,
            new Page.GetByRoleOptions().setName("Enregistrer")).click();
        return this;
    }

    /**
     * Ajoute une question de type date.
     */
    public FormsEditPage addDateQuestion(String title) {
        chooseQuestionType("Date", true);
        page.getByRole(AriaRole.TEXTBOX,
            new Page.GetByRoleOptions().setName("Titre *")).click();
        page.getByRole(AriaRole.TEXTBOX,
            new Page.GetByRoleOptions().setName("Titre *")).fill(title);
        page.getByRole(AriaRole.BUTTON,
            new Page.GetByRoleOptions().setName("Enregistrer")).click();
        return this;
    }

    /**
     * Ajoute une question de type commentaire avec texte riche.
     */
    public FormsEditPage addCommentQuestion(String customCode, String commentText) {
        chooseQuestionType("Commentaire", false);
        page.getByRole(AriaRole.TEXTBOX,
            new Page.GetByRoleOptions().setName("Code personnalisé")).click();
        page.getByRole(AriaRole.TEXTBOX,
            new Page.GetByRoleOptions().setName("Code personnalisé")).fill(customCode);
        // Saisir le texte dans l'iframe Rich Text Area
        FrameLocator richTextIframe = page.frameLocator("iframe[title=\"Rich Text Area\"]");
        richTextIframe.locator("html").click();
        richTextIframe.getByLabel("Zone de texte riche. Appuyez").fill(commentText);
        page.getByRole(AriaRole.BUTTON,
            new Page.GetByRoleOptions().setName("Enregistrer")).click();
        return this;
    }

    /**
     * Choisit le type de la question a ajouter. Depuis LUT-33722 (forms 4.1.0-SNAPSHOT), le bouton du bas de la liste
     * ouvre la modale {@code #fieldTypeModal2}, dont chaque type est un bouton {@code view_createQuestion} ; le menu
     * « Actions » d'une question ne propose plus l'ajout. Sinon, gabarit d'origine : bouton « Ajouter une question »,
     * precede du menu « Actions » de la premiere question quand la liste en porte deja.
     */
    private void chooseQuestionType(String typeLabel, boolean viaActionsMenu) {
        Locator opener = page.locator("[data-bs-target='#fieldTypeModal2']");
        if (opener.count() > 0) {
            opener.click();
            // Nom accessible = libelle du type (« Zone de texte court »...) : correspondance par sous-chaine, comme l'ancien
            // gabarit ; l'appel echoue si plusieurs types correspondent.
            page.locator("#fieldTypeModal2").getByRole(AriaRole.BUTTON,
                new Locator.GetByRoleOptions().setName(typeLabel)).click();
            return;
        }
        if (viaActionsMenu) {
            page.locator("#question-list").getByRole(AriaRole.BUTTON,
                new Locator.GetByRoleOptions().setName("Actions")).first().click();
        }
        page.getByRole(AriaRole.BUTTON,
            new Page.GetByRoleOptions().setName("Ajouter une question")).click();
        page.getByRole(AriaRole.BUTTON,
            new Page.GetByRoleOptions().setName(typeLabel)).click();
    }

    /**
     * Decoche la case "Finale" d'une etape et valide.
     */
    public FormsEditPage uncheckFinalAndSave() {
        page.getByRole(AriaRole.CHECKBOX,
            new Page.GetByRoleOptions().setName("Finale")).uncheck();
        page.getByRole(AriaRole.BUTTON,
            new Page.GetByRoleOptions().setName("OK")).click();
        return this;
    }

    /**
     * Configure la transition d'une etape via navigation directe.
     * Extrait l'id_step depuis le lien a.searchable contenant le nom de l'etape,
     * puis navigue vers createTransition.
     */
    public FormsEditPage configureStepTransition(String formId, String stepName) {
        page.navigate(baseUrl + "/jsp/admin/plugins/forms/ManageSteps.jsp?view=manageSteps&id_form=" + formId);
        page.waitForLoadState();
        Locator stepLink = page.locator("a.searchable",
            new Page.LocatorOptions().setHasText(stepName)).last();
        String href = stepLink.getAttribute("href");
        String stepId = href.split("id_step=")[1].split("&")[0];
        // Amorce du JspBean des transitions (il ne connait le formulaire que par la liste), puis creation
        page.navigate(baseUrl + "/jsp/admin/plugins/forms/ManageTransitions.jsp?view=manageTransitions&id_step=" + stepId);
        page.waitForLoadState();
        page.navigate(baseUrl + "/jsp/admin/plugins/forms/ManageTransitions.jsp?view=createTransition&id_step=" + stepId);
        page.waitForLoadState();
        if (page.locator("select[name='nextStep']").count() == 0) {
            // Depuis LUT-33722, l'ecran affiche un etat vide quand toutes les cibles sont deja liees : c'est le cas
            // quand l'etape suivante a ete creee avec cette etape pour etape precedente (transition automatique).
            page.navigate(baseUrl + "/jsp/admin/plugins/forms/ManageTransitions.jsp?view=manageTransitions&id_step=" + stepId);
            page.waitForLoadState();
            if (page.locator("a[href*='view=confirmRemoveTransition']").count() == 0) {
                throw new IllegalStateException("Aucune etape cible proposee et aucune transition existante pour l'etape '"
                    + stepName + "' (" + stepId + ")");
            }
            return this;
        }
        page.getByRole(AriaRole.BUTTON,
            new Page.GetByRoleOptions().setName("OK")).click();
        return this;
    }

    /**
     * Publie le formulaire en modifiant les dates de disponibilite
     * sur la page modifyForm.
     */
    public FormsEditPage publishOnPortal(String formId, String startDate, String endDate) {
        page.navigate(baseUrl + "/jsp/admin/plugins/forms/ManageForms.jsp?view=modifyForm&id_form=" + formId);
        page.waitForLoadState();

        // Definir la date de debut via flatpickr (#availabilityStartDate)
        page.evaluate("(date) => {\n"
            + "  const input = document.querySelector('#availabilityStartDate');\n"
            + "  if (input && input._flatpickr) {\n"
            + "    input._flatpickr.setDate(date, true);\n"
            + "  }\n"
            + "}", startDate);

        // Definir la date de fin via flatpickr (#availabilityEndDate)
        page.evaluate("(date) => {\n"
            + "  const input = document.querySelector('#availabilityEndDate');\n"
            + "  if (input && input._flatpickr) {\n"
            + "    input._flatpickr.setDate(date, true);\n"
            + "  }\n"
            + "}", endDate);

        // Cliquer sur le bouton "Modifier le formulaire" par son name
        page.locator("button[name='action_modifyForm']").click();
        page.waitForLoadState();
        return this;
    }

    /**
     * Affiche les etapes du formulaire.
     */
    public FormsEditPage clickShowSteps() {
        page.getByRole(AriaRole.BUTTON,
            new Page.GetByRoleOptions().setName(" Afficher les étapes")).click();
        return this;
    }

    /**
     * Navigue vers la page de modification (etapes) d'un formulaire par son nom.
     * Extrait l'id_form depuis la liste des formulaires puis navigue vers ManageSteps.
     */
    public FormsEditPage clickFormByName(String formName) {
        String formId = resolveFormId(formName);
        page.navigate(baseUrl + "/jsp/admin/plugins/forms/ManageSteps.jsp?view=manageSteps&id_form=" + formId);
        page.waitForLoadState();
        return this;
    }

    /**
     * Clique sur une etape par son nom (dernier element correspondant).
     */
    public FormsEditPage clickStepByName(String stepName) {
        // TODO(url-refactor): confirm URL — no id_form is available in this signature to reach the
        // steps list, and there is no confirmed direct "open step" URL (a step is reached via
        // ManageQuestions.jsp?view=manageQuestions&id_step=ID which requires an id_step). Kept as
        // a click. Use navigateToStepQuestions(formId, stepName) when the id_form is known.
        page.getByRole(AriaRole.LINK,
            new Page.GetByRoleOptions().setName(stepName).setExact(true)).last().click();
        return this;
    }

    /**
     * Resout l'id d'un formulaire a partir de son nom via la liste des formulaires
     * (mirror du pattern d'extraction d'id de FormsListPage).
     */
    private String resolveFormId(String formName) {
        page.navigate(baseUrl + "/jsp/admin/plugins/forms/ManageForms.jsp?view=manageForms");
        page.waitForLoadState();
        Locator editLink = page.locator("a[href*='view=manageSteps'][title='" + formName + "']");
        String href = editLink.getAttribute("href");
        if (href != null && href.contains("id_form=")) {
            return href.split("id_form=")[1].split("&")[0].split("#")[0];
        }
        return null;
    }

}
