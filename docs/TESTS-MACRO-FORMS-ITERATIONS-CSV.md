# Tests macro Forms : regroupement itératif et export CSV (LUT-35161)

Recette e2e du ticket LUT-35161, corrigé dans plugin-forms par 83eaa5f3 « LUT-35161: CSV export keeps iteration
order ». Avant correction, l'export CSV regroupait les colonnes par question (Nom (1), Nom (2), Nom (3), Prénom (1)…).
Après correction, il les range itération par itération (Nom (1), Prénom (1), Date (1), Nom (2)…). L'export PDF n'est
pas touché par le correctif et reste hors de ce document.

| | |
| --- | --- |
| `baseUrl` | `http://localhost:18086/lutece` (admin / adminadmin) |
| Instance | banc lpe2e (skill lutecepowers `lutece-e2e`) monté sur plugin-forms upstream `develop` |
| Plugin | `plugin-forms-4.1.0-SNAPSHOT.jar` (`/site/WEB-INF/lib`), sources upstream `develop` 918762d9, qui contient 83eaa5f3 ; `CSVHeader.orderColumns` et `getParentDisplays` présents dans le jar déployé (vérifié par `javap`) |
| Autres | `lutece-core-8.1.0-SNAPSHOT`, `plugin-filegenerator-3.1.0-SNAPSHOT`, `plugin-genericattributes-3.2.0-SNAPSHOT` |
| Exploration | 2026-12-07, sonde Playwright jetable (supprimée) |
| Relancer l'instance | `lpe2e build && KEEP=1 lpe2e up` depuis le clone de plugin-forms |
| Droits | `VIEW_TEMP_FILES` (« Mes demandes de fichiers ») est donné à l'admin par `e2e/harness/db/seed-forms.sql` du banc, qui attribue tous les droits déclarés : rien à ajouter au seed |

Données laissées sur l'instance par l'exploration : formulaire 33 « Iterations CSV 625675 » (étape 71, questions
174 Nom, 175 Prénom, 176 Date, groupe 24 / affichage 200), réponses 67 et 68, fichiers 1 et 2 de « Mes demandes de
fichiers ». Un groupe 25 a été créé puis supprimé.

## Inventaire

Légende de la colonne brique : **existante** (classe du worktree upstream `ae8bcea`), **à écrire** (nouvelle brique ou
évolution d'une brique existante), **négative** (brique `Refuse…` qui asserte le refus et l'absence d'effet).

### Configuration BO

| écran | action | sélecteur relevé | message de succès exact | brique | risque |
| --- | --- | --- | --- | --- | --- |
| `ManageForms.jsp` | créer le formulaire | (brique) | (brique) | existante : `CreateFormMacroTest` | aucun, passée sur l'instance |
| `ManageSteps.jsp` | créer l'étape unique, initiale et finale | (brique) | (brique) | existante : `CreateStepMacroTest` avec `StepDataSet.finalStep(...)` | aucun |
| `ManageQuestions.jsp?view=manageQuestions&id_step=S` | ajouter Nom (texte), Prénom (texte), Date (date) | (brique) ; ids relus ensuite par `a[href*='id_question=']` | (brique) | existante : `AddQuestionMacroTest` avec `QuestionDataSet.of(QuestionType.TEXT, "Nom")`, `TEXT "Prénom"`, `DATE "Date"`, puis `VerifyQuestionsListedMacroTest` | le titre accentué « Prénom » passe tel quel, jusque dans l'en-tête CSV |
| `ManageQuestions.jsp?view=createGroup&id_step=S` | créer le groupe itératif avec minimum 2 et maximum 4 | `#group-title` (required) ; accordéon `button[data-bs-target='#iterate_groupChild']` (« Gérer l'itération du groupe ») ; `#iterationMin` (number, défaut 1, min=1) ; `#iterationMax` (number, défaut 1, min=0) ; `#iterationAddLabel`, `#iterationRemoveLabel` ; `button[name='action_createGroup']` (« OK ») | retour sur `view=manageQuestions` et toast « Groupe créé » | à écrire : évolution de `CreateGroupMacroTest` et de `GroupDataSet` (`repeatable(title, min, max)`). La brique actuelle ne pose que `#iterationMax` et ne relit rien. Preuve à ajouter : `view=modifyGroup&id_step=S&id_group=G` relu par `FormsNonRegSupport.groupIterations` = `2..4` (relevé : 2 et 4 après création directe) | `id_group` (lien `a[href*='view=modifyGroup']`) n'est pas l'id d'affichage gardé dans `ctx.groups` (24 contre 200) : il faut résoudre les deux |
| `ManageQuestions.jsp?view=createGroup` | refus : minimum supérieur au maximum (5 / 4) | mêmes champs | `#messages_errors_div.alert-danger` : « Le nombre d'itération minimum ne peut pas être supérieur au nombre d'itération maximum » ; URL `view=createGroup&id_parent=0&…ScopeId=…`, champs remis à 1 / 1 | négative : `RefuseGroupIterationMinAboveMaxMacroTest`. Effet absent prouvé par différence des `id_group` des liens `view=modifyGroup` de l'étape | règle : `AbstractFormQuestionJspBean.java:848`, `getIterationMax() != 0 && getIterationMin() > getIterationMax()`. Un maximum à 0 (illimité) n'est donc jamais refusé. Appelée en création (`:419`) et en modification (`:487`) |
| `ManageQuestions.jsp?view=modifyGroup&id_step=S&id_group=G` | modifier le minimum d'un groupe existant | `#iterationMin`, `#iterationMax` (accordéon ouvert d'office) ; `button[name='action_modifyGroup']` (« OK ») | retour sur `view=manageQuestions` et toast « Groupe modifié » ; relu `min=2 max=4` | à écrire : évolution de `ModifyGroupMacroTest` (aujourd'hui titre seul) et de `GroupModifyDataSet` (itérations). Non requise par le parcours tête d'affiche, qui pose le minimum à la création | même validation `:487` que la création |
| `ManageQuestions.jsp?view=moveComposite&id_step=S&id_display=D` | ranger les trois questions dans le groupe, dans l'ordre Nom, Prénom, Date | (brique) assistant `select[name=id_step]`, `select[name=id_parent]`, `select[name=displayOrder]`, `button[name='action_moveComposite']` | (brique) | existante : `MoveQuestionMacroTest` avec `MoveQuestionDataSet.toGroup(q, 0, 0)` pour q = 0, 1, 2 (dernière position). Passée trois fois | l'ordre des questions dans le groupe fixe l'ordre des colonnes : ne pas le laisser au hasard |
| `ManageFormExport.jsp?view=manageExport&id_form=F`, onglet « Configuration des questions exportables » | rendre Nom, Prénom et Date exportables en CSV | onglet `a[href='#export-2']` ; interrupteur `#exportable_<idQuestion>` (`name=exportable`, `data-query` = GET `action=modifyExportableQuestion&id_form=F&id_question=Q&exportable=true&token=…`) ; interrupteur global `#export_all` ; ordre `select#export_display_order_<idQuestion>` | rechargement sur `…&activeTabPannel2=true#exportable_<id>` ; aucun message relevé ; relu : les trois cases cochées | à écrire : `SetQuestionsExportableMacroTest`. Preuve : cases `#exportable_<id>` cochées après un rechargement | **bloquant pour la recette** : une question créée en BO n'est pas exportable par défaut (les trois cases étaient décochées). Le premier export (10 h 37) ne portait que les 4 colonnes communes, sans aucune réponse. Le tri `getExportDisplayOrder` (`CSVFileGenerator.java:125-126`) précède l'ordre par itération |
| `ManageForms.jsp?view=modifyForm` | publier | (brique) | (brique) | existante : `PublishFormMacroTest` | aucun |

### Soumission FO

Le formulaire s'ouvre sur `Portal.jsp?page=forms&view=stepView&id_form=F` (`&init=true` repart d'une saisie vierge).
Chaque itération est un `fieldset.step-group-item` d'id `fieldset-group_<G>_<k>` (k à partir de 0), légende
« Personnes 625675 », puis « Personnes 625675 (2) », etc. Les champs s'appellent `nIt<k>_attribute<idQuestion>`.

| écran | action | sélecteur relevé | message de succès exact | brique | risque |
| --- | --- | --- | --- | --- | --- |
| `view=stepView` | ouvrir le formulaire publié | `form#form-validate` (POST multipart) | aucun | existante : `OpenFormFOMacroTest` | bannière cookies : `MacroSupport.dismissCookieBanner` |
| `view=stepView` | constater le nombre d'itérations et les contrôles disponibles | `fieldset.step-group-item[id^='fieldset-group_<G>_']` ; ajout `button#group_add_<G>_<dernier k>[name='action_addIteration'][value=<id d'affichage du groupe>]`, seulement dans la dernière itération ; retrait `button#group_remove_<G>_<k>[name='action_removeIteration'][value='<G>_<k>']`, dans chaque itération | à l'ouverture : **2 itérations** (= minimum), bouton d'ajout présent, **aucun** bouton de retrait | à écrire : `VerifyIterationsFOMacroTest` (dataset : groupe, nombre attendu, ajout possible, retrait possible) | le libellé des boutons est vide (`.btn-label`) ; le texte accessible est le titre du groupe (`.visually-hidden`). Viser `name`/`id`, jamais le libellé |
| `view=stepView` | ajouter une itération (2 → 3) | `button[name='action_addIteration']` (submit, `formnovalidate`) | retour sur `Portal.jsp?page=forms#group_add_<G>_<k>` ; les valeurs déjà saisies sont reportées | existante : `AddIterationFOMacroTest`, **à appeler avant toute saisie** | la brique renavigue vers `view=stepView` sans `init` : le nombre d'itérations est gardé en session, mais les saisies non postées sont perdues (relevé : `ViaBrique` et `Saisi1` effacés). Attente fixe de 500 ms dans la brique |
| `view=stepView` à 4 itérations | refus : ajouter au-delà du maximum | absence de `button[name='action_addIteration']` (relevé : 0 à 4 itérations) | sans objet. Ajout forcé par un bouton injecté : toujours 4 itérations, aucune alerte | négative : `RefuseIterationAboveMaxFOMacroTest`. Chemin réel : absence du contrôle. Variante forcée, si on la garde : « à calibrer » (§4-bis.5) | règle : `CompositeGroupDisplay.java:380` (`isIterable` : maximum > 0 et maximum - 1 <= index courant), appliquée par `iterate` (`:406`). Le refus est silencieux |
| `view=stepView` | retirer une itération (4 → 3) | `button[name='action_removeIteration'][value='<G>_<k>']` | retour sur `#group_add_<G>_<k>` ; retrait de la dernière : les autres valeurs restent | existante : `RemoveIterationFOMacroTest`, avec réserve | la brique clique le **premier** bouton visible, donc l'itération 0, et renavigue comme l'ajout. Pour le parcours, mieux vaut ajouter une seule itération (2 → 3) et ne rien retirer |
| `view=stepView` à 2 itérations | refus : retirer sous le minimum | absence de `button[name='action_removeIteration']` à 2 itérations | sans objet. Retrait forcé de `24_0` : toujours 2 itérations, aucune alerte | négative : `RefuseIterationBelowMinFOMacroTest` (même remarque sur la variante forcée) | règle : `CompositeGroupDisplay.java:437` (index hors bornes, ou nombre d'itérations <= minimum : retour sans effet) |
| `view=stepView` | renseigner Nom, Prénom, Date d'une itération donnée | texte : `#nIt<k>_attribute<idQuestion>`. Date : champ visible `#nIt<k>_attribute<id>` (`input.lutece-datepicker`, sans `name`) où l'on tape les chiffres (`12011990`) ; le script `initDateTyping` met en forme et alimente le champ caché `#nIt<k>_attribute<id>_hidden` (`name=nIt<k>_attribute<id>`) | relu : visible `12/01/1990`, caché `1990-1-12 00:00:00` | à écrire : `FillIterationFieldFOMacroTest` (dataset : question, itération, valeur, type). `FillFieldFOMacroTest` ne vise que l'itération 0 (relevé : `nIt0=ViaBrique`, `nIt1` vide) et, pour une date, clique toujours le 15 du mois courant (`2026-12-15 00:00:00`) : trois itérations ne peuvent pas recevoir trois dates distinctes | la saisie tapée alimente le champ caché sur cette version ; le Javadoc de `FillFieldFOMacroTest` dit le contraire (relevé plus ancien). La brique doit asserter le champ caché |
| `view=stepView` puis `Portal.jsp?page=forms` | voir le récapitulatif | `#action_formResponseSummary` (« Voir le récapitulatif ») ; doublon `aria-hidden` en tête de formulaire | `.alert-primary` : « Merci de bien vérifier le récapitulatif de votre demande ci-dessous. Vous pouvez modifier les informations saisies si besoin avant de valider votre demande. » ; récapitulatif « Nom : Martin / Prénom : Charlie / Date : 12/01/1990 / Nom : Durand … » dans l'ordre des itérations | existante : `GoToSummaryFOMacroTest` | aucun |
| récapitulatif | valider | `button[name='action_doSaveResponseSummary']` (« Valider le récapitulatif ») | aucun : retour sur un formulaire vierge `view=stepView&id_form=F` | existante : `ValidateSummaryFOMacroTest` | succès invisible en FO : la preuve est en BO |

### Contrôle BO et export CSV

| écran | action | sélecteur relevé | message de succès exact | brique | risque |
| --- | --- | --- | --- | --- | --- |
| `MultiviewForms.jsp?current_selected_panel=forms&id_form=F&items_per_page=100000` | retrouver la réponse, après indexation | `[data-url*='id_form_response=']` ; indexation : `ManageFormsSearchIndexation.jsp`, `button[name='incremental']` | réponse 67, puis 68, listées | existante : `VerifyResponseRecordedMacroTest` avec `ResponseCheckDataSet.of(1)` | la réponse 67 était listée avant même l'indexation : ne pas en faire une règle, garder l'indexation |
| `ManageDirectoryFormResponseDetails.jsp?view=view_form_response_details&id_form_response=N` (lien `data-url` de la multivue) | relire les valeurs itération par itération | `#steps-content li[data-display-control='<idQuestion>_<k>']`, titre `> .row > .col-sm-3`, valeur `> .row > .col-sm-9` | lignes relevées : `174_0 Nom Martin`, `175_0 Prénom Charlie`, `176_0 Date 12/01/1990`, `174_1 Nom Durand`, … `176_2 Date 05/03/2001` | à écrire : `VerifyIteratedResponseValuesMacroTest`, indexé par `data-display-control`. `VerifyResponseValuesMacroTest` échoue sur une réponse itérée : « Question 'Nom' affichee deux fois dans le detail de la reponse 67 » (rejoué sur l'instance) | aucun |
| multivue filtrée sur le formulaire | lancer l'export CSV | `#btn_export` (menu « Exporter », en-tête « Exporter les réponses filtrées ») → `button[data-format-export='forms.csvExport']` (« Export CSV »). Le script pose `#format_export` et ajoute `action_doExportResponses`, puis poste `form#searchForm` | `.alert-success` : « Votre demande est en cours de traitement. Le fichier sera disponible dans 'Mes demandes de fichiers' dans quelques minutes. » (suivi du lien « Ouvrir mes demandes de fichiers ») | à écrire : `ExportResponsesCsvMacroTest`, qui **remplace** `ExportResponsesMacroTest` pour cet usage (voir plus bas) | export **asynchrone** (filegenerator), aucun téléchargement direct (relevé : rien en 8 s) |
| `jsp/admin/plugins/filegenerator/ManageMyFiles.jsp` | récupérer le fichier | nouvelle ligne `li.file-item`, identifiée par différence des `file_id` des liens `a[href*='confirmDeleteFile'][href*='file_id=']` ; téléchargement : lien de la même ligne `a:not([href*='confirmDeleteFile'])` = `jsp/admin/file/download?provider=fileGeneratorDatabaseFileStoreProvider&data=…` | ligne : « Génération terminée 7 déc. 2026 10:39 iterations_csv_625675_2026-12-07-10-39-44.zip Export des réponses au format CSV » (prête dès la première relecture) | dans `ExportResponsesCsvMacroTest` (même chemin que `ExportAppointmentsMacroTest`, présent seulement dans le clone principal, non commité) | **zip** : `forms.export.csv.zip=true` dans `WEB-INF/conf/plugins/forms.properties` (défaut du code : false, `CSVFileGenerator.java:65`). La brique doit accepter `.zip` (une entrée `.csv`) et `.csv`. Horodatage du nom en heure serveur (UTC). Nettoyage : `view=confirmDeleteFile`, comme `AppointmentCleanup` |
| fichier CSV extrait | vérifier en-têtes et ordre des colonnes | voir le format ci-dessous | en-têtes et lignes ci-dessous | à écrire : `VerifyCsvExportMacroTest` (en-têtes exacts, et ligne d'une réponse retrouvée par ses valeurs) ; chemin du fichier à porter dans le contexte (`FormsContext.lastExportedCsv`, sur le modèle de `lastExportedJson`) | les lignes sortent de la plus récente à la plus ancienne (68 avant 67) et aucune colonne ne porte l'id de réponse : repérer une ligne par son contenu |
| multivue sans filtre formulaire (`id_form=-1`) | refus : exporter sans avoir choisi de formulaire | `#btn_export[disabled]`, `title` « Veuillez sélectionner un formulaire avant de réaliser une demande d'export » | sans objet ; aucun nouveau fichier dans « Mes demandes de fichiers » | négative : `RefuseExportWithoutFormFilterMacroTest` (bouton désactivé avec son titre, et aucun nouveau `file_id`) | règle : `MultiviewFormsJspBean.java:372-386` (filtre formulaire absent ou égal à -1, message `forms.export.error.filter`). Par le chemin réel, on ne voit que le bouton désactivé : le message serveur n'est atteignable qu'en forgeant un POST |

### Format CSV relevé


- Encodage UTF-8 **avec BOM** (`EF BB BF`, `CSVFileGenerator.java:117-119`), séparateur `;` (datastore
  `DS_KEY_FORM_CSV_SEPARATOR`, défaut `;`, `MultiviewConfig.java:60`), chaque cellule entre guillemets, un `;` en fin
  de chaque ligne (donc une cellule vide de plus au découpage), fin de ligne LF.
- Colonnes communes : `Formulaire`, `Créé le`, `Modifié le`, `État` (vide sans workflow).
- Colonnes itérées : `<titre de la question> (<k+1>)` (`CSVUtil.java:46-47`, `:89`), une série par itération, jusqu'au
  plus grand nombre d'itérations **effectivement soumises** parmi les réponses (ici 3), pas jusqu'au maximum du groupe
  (4).
- En-têtes observés : `Formulaire;Créé le;Modifié le;État;Nom (1);Prénom (1);Date (1);Nom (2);Prénom (2);Date (2);Nom (3);Prénom (3);Date (3);`
- Réponse 67 (3 itérations) : `Iterations CSV 625675;07/12/2026;07/12/2026;;Martin;Charlie;12/01/1990;Durand;Camille;23/02/1985;Petit;Léa;05/03/2001;`
- Réponse 68 (2 itérations, au minimum) : `…;Bernard;Alice;30/06/1970;Robert;Zoé;01/12/1999;;;;` (cellules de l'itération 3 vides).
- Ordre observé = ordre corrigé, conforme à `CSVHeaderTest.testOrderColumnsGroupIterationByIteration` (`:134`) et à
  `CSVHeader.orderColumns` (`:158`). L'ordre fautif décrit dans le ticket (`Nom (1);Nom (2);Nom (3);Prénom (1)…`) n'a
  pas été observé sur cette instance.

## Constats sur les briques existantes

- `GroupDataSet` / `CreateGroupMacroTest` : seul le maximum est posé (`repeatable(title, max)`) ; aucun champ pour le
  minimum, alors que l'écran expose `#iterationMin`. Aucune relecture des bornes après création.
- `FillFieldFOMacroTest` : ne vise que la première occurrence d'un libellé, donc l'itération 0. Pour une date, il passe
  par le calendrier et choisit toujours le 15 du mois courant. Il ne sait donc pas remplir une itération donnée ni poser
  une date choisie.
- `AddIterationFOMacroTest` / `RemoveIterationFOMacroTest` : chacune renavigue vers le formulaire, ce qui perd les
  saisies non postées. La suppression vise l'itération 0. Leurs `Assumptions` (« aucun bloc d'itération ») portent sur
  un élément relevé à l'exploration : contraire à §4-bis.2 pour un usage dans ce parcours. **Relecture 1 :**
  `AddIterationFOMacroTest.run` est désormais strict (bouton `action_addIteration` de valeur = id d'affichage exigé,
  échec et non saut ; n → n+1 itérations relues) ; `RemoveIterationFOMacroTest` garde ses `Assumptions` (dette).
- `ExportResponsesMacroTest` : **ne prouve rien**. Rejouée deux fois sur l'instance, elle passe sans produire de fichier
  (`Mes demandes de fichiers` : 2 avant, 2 après). Avec un filtre formulaire en session, elle clique `#btn_export` (le
  premier contrôle visible « Exporter »), qui ne fait qu'ouvrir le menu (`aria-expanded=true`). Sans filtre, le bouton
  est désactivé : le clic expire, l'exception est avalée, et le repli « l'URL contient forms » est vrai. Elle navigue
  vers `MultiviewForms.jsp` sans `id_form` et dépend donc du filtre resté en session. Elle sert aujourd'hui dans
  `MultiviewResponsesSuite`, `FormsNonRegResponsesSuite` et `FormsNonRegVolumeSuite`.
- `VerifyResponseValuesMacroTest` : indexe les valeurs par titre de question et refuse un titre en double. Elle échoue
  donc sur toute réponse à un groupe itéré.

## Parcours tête d'affiche proposé (ordre des briques)

`CreateFormMacroTest` → `CreateStepMacroTest(finalStep)` → `AddQuestionMacroTest` ×5 (Dossier, Nom, Prénom, Date,
Observations) → `VerifyQuestionsListedMacroTest` → `CreateGroupMacroTest(repeatable(title, 2, 4))` *(évolution)* →
`MoveQuestionMacroTest.toGroup` ×3 → `MoveQuestionMacroTest.toStep` (Observations, après le groupe) →
`SetQuestionsExportableMacroTest` ×5 → `PublishFormMacroTest` →
`OpenFormFOMacroTest` → `VerifyIterationsFOMacroTest(2, ajout oui, retrait non)` → `AddIterationFOMacroTest` (avant
saisie) → `VerifyIterationsFOMacroTest(3, …)` → `FillIterationFieldFOMacroTest` ×10 (`DossierDataSet.familleMartin()` :
« Famille Martin », Martin/Charlie/12-01-1990, Durand/Camille/23-02-1985, Petit/Léa sans date, « Trois personnes ») →
`GoToSummaryFOMacroTest` → `ValidateSummaryFOMacroTest` → `VerifyResponseRecordedMacroTest(of(1))` →
`VerifyIteratedResponseValuesMacroTest` → même soumission pour `familleBernard()` (2 personnes : Bernard/Alice/30-06-1970,
Robert/Zoé/01-12-1999, « Deux personnes ») → `ExportResponsesCsvMacroTest` → `VerifyCsvExportMacroTest` (deux lignes,
trois séries). Nettoyage : `FormsNonRegSupport.cleanup` (fichiers d'export compris).

Aucune donnée externe non provisionnable : aucun `Assumptions` n'est justifié dans ce parcours. Le parcours passe
pourtant par trois briques existantes qui en gardent : `PublishFormMacroTest:54`, `OpenFormFOMacroTest:53` et
`ValidateSummaryFOMacroTest:56`. Depuis le tour 4, les `standalone` qui les traversent portent
`@ExtendWith(SkipIsFailureExtension.class)` : un saut y devient un échec.

## Briques écrites (2026-12-07)

Écrites et rejouées sur l'instance ci-dessus (forms 918762d9), par l'agent
`e2e-redaction-briques`. Aucun commit. Les 12 lignes « à écrire » de l'inventaire sont couvertes, plus le renforcement
d'`ExportResponsesMacroTest`.

### Catalogue

| brique | dataset | action | effet prouvé (comment) | écrit dans le ctx |
| --- | --- | --- | --- | --- |
| `CreateGroupMacroTest` (évolution) | `GroupDataSet.repeatable(title, min, max)` (nouveau composant `iterationMin`) | crée le groupe, pose `#iterationMin` / `#iterationMax` | groupe nouveau par différence des cartes `#group-<id_display>`, titre relu à l'égalité ; `id_group` lu sur le lien `view=modifyGroup` ; bornes relues sur `view=modifyGroup` = `min..max` (pour tous les appelants, y compris 1..1) | `groups[]` avec `groupId`, `iterationMin`, `iterationMax` |
| `ModifyGroupMacroTest` (évolution) | `GroupModifyDataSet.iterations(index, min, max)` (composants `iterationMin`, `iterationMax`, null = inchangé) | modifie titre et/ou bornes | mêmes cartes avant/après, titre relu, bornes relues sur `view=modifyGroup`, y compris pour un simple renommage (inchangées) | `groups[].title`, bornes, `groupId` |
| `RefuseGroupIterationMinAboveMaxMacroTest` (négative) | `GroupDataSet.repeatable("Personnes refuse", 5, 4)` | soumet min 5 / max 4 | message exact dans `#messages_errors_div.alert-danger li`, retour sur `view=createGroup` ; mêmes cartes de groupe avant/après, aucun groupe au titre refusé | rien |
| `SetQuestionsExportableMacroTest` | `ExportableQuestionsDataSet.of(titres…)` / `defaults()` (Nom, Prénom, Date) | clique `#exportable_<id>` de l'onglet `#export-2` | écran rouvert à neuf, interrupteurs cochés | rien |
| `VerifyIterationsFOMacroTest` | `IterationStateDataSet.of(n, ajout, retrait)` | lit la page FO courante | nombre exact de `fieldset#fieldset-group_<G>_<k>`, indices contigus, légendes exactes, boutons d'ajout (`group_add_<G>_<n-1>` = id d'affichage, dernière itération seulement) et de retrait (`<G>_<k>`) présents ou absents exactement | rien |
| `RefuseIterationAboveMaxFOMacroTest` (négative) | `IterationStateDataSet.of(4, false, true)` | groupe au maximum | absence du bouton d'ajout et d'alerte ; puis ajout forcé (bouton injecté, **à calibrer**) : toujours 4 itérations | rien |
| `RefuseIterationBelowMinFOMacroTest` (négative) | `IterationStateDataSet.of(2, true, false)` | groupe au minimum | absence de tout bouton de retrait et d'alerte ; puis retrait forcé de `<G>_0` (bouton injecté, **à calibrer**) : toujours 2 itérations | rien |
| `FillIterationFieldFOMacroTest` | `IterationFieldDataSet.of(question, itération ≥ 1, valeur)` (composant `groupIndex`, `onGroup(i)`, `outsideGroup(question, valeur)`) ; `DossierDataSet.fields()` | saisit `#nIt<k-1>_attribute<id>` ; date tapée en chiffres ; case à cocher : coche l'unique case dont le libellé égale le choix (tour 4) | champ dans exactement `fieldset-group_<ctx.groups[i].groupId>_<k-1>`, ou hors de tout groupe pour une question racine ; valeur relue ; date : visible `jj/mm/aaaa` **et** caché soumis `aaaa-m-j 00:00:00` ; case : liste des choix cochés égale à `[choix]` | rien |
| `VerifyIteratedResponseValuesMacroTest` | `DossierDataSet.familleMartin()` / `familleBernard()` (Allergie décochée en 1, cochée en 2) / `defaults()` | ouvre le détail BO de `ctx.lastResponseId` par le lien de la multivue | « Dossier » et « Observations » en `<id>_0`, chaque ligne `data-display-control=<id>_<k>` du groupe : titre et valeur exacts (valeur vide : ligne absente ou vide) ; aucune autre ligne de ces questions | rien |
| `ExportResponsesCsvMacroTest` | `ExportDataSet.csv()` (nouveau composant `timeoutSeconds`) | menu `#btn_export` → `forms.csvExport` | fichier nouveau par différence des `file_id`, « Génération terminée », description « Export des réponses au format CSV », téléchargé ; zip à une entrée `.csv` ou csv ; une ligne par réponse listée dans la multivue, chacune nommant le formulaire | `lastExportedCsv`, `exportFileIds` |
| `VerifyCsvExportMacroTest` | `CsvExportDataSet(colonnes, lignes, état)`, `of(séries, DossierDataSet…)` / `defaults()` (Martin 3 personnes répondu avant l'ajout de « Allergie », Bernard 2 personnes, Allergie décochée puis cochée, 3 séries) | lit `ctx.lastExportedCsv` | BOM, UTF-8 strict, LF, guillemets, `;` après chaque cellule ; en-tête exact (Dossier, séries itération par itération, Observations) ; autant de lignes que de réponses attendues, chacune égale à exactement une ligne distincte, cellules vides comprises | rien |
| `RefuseExportWithoutFormFilterMacroTest` (négative) | `ExportDataSet.csv()` | onglet A filtré sur le formulaire (menu actif) ; onglet B, même session, `id_form=-1` (filtre = -1, menu désactivé, titre = message) ; clic « Export CSV » dans A | message exact `forms.export.error.filter` dans `#messages_errors_div.alert-danger li` de la multivue, aucune alerte d'acceptation, aucun `file_id` nouveau | rien |
| `ExportResponsesMacroTest` (renforcée) | `ExportDataSet.csv()` / `pdf()` | CSV : délègue à `ExportResponsesCsvMacroTest` ; PDF : même moteur, `forms.pdfExport` | PDF : fichier nouveau achevé, description « Export des réponses au format PDF », `%PDF-` en tête et `%%EOF` en fin (ou archive dont chaque entrée l'est) ; autre format : échec explicite | `exportFileIds` (CSV : aussi `lastExportedCsv`) |
| `OpenFormNewEntryFOMacroTest` (ajoutée le 2026-12-08, hors inventaire) | aucun (`run(ctx)`) | relit en BO l'étape badgée « Initiale », ses composants et le minimum de chaque groupe ; puis, depuis `Portal.jsp?page=forms&view=listForm`, suit le lien du formulaire (`id_form` parsé, `init=true` exigé), lu dans le DOM | `id_form` et `id_step` (étape initiale) du `form#form-validate` ; ensemble exact des blocs `display_field_<question>_<itération>` égal à la structure BO : itération 0 hors groupe, 0..min-1 dans un groupe. Une question ajoutée absente ou des itérations reprises de la session échouent ; lien absent : échec lisible | rien |

Code partagé ajouté : `FormsExportSupport` (moteur d'export filegenerator, lecteur CSV strict, nettoyage des fichiers),
`IterationFormProvisioning` (auto-provisionnement des `standalone`, pas une brique : Dossier, groupe « Personnes »
Nom/Prénom/Date de 2 à 4 itérations, Observations ; depuis le tour 4, `addAllergie` ajoute au groupe la case « Allergie »
après une première réponse, et `submit` ouvre le FO par la brique `OpenFormNewEntryFOMacroTest`). Champs ajoutés à `FormsContext` :
`GroupRef.groupId`, `GroupRef.iterationMin`, `GroupRef.iterationMax`, `lastExportedCsv`, `exportFileIds`.

### À calibrer

- `RefuseIterationAboveMaxFOMacroTest` et `RefuseIterationBelowMinFOMacroTest` : la seconde moitié de la preuve (refus
  **serveur**) soumet le formulaire par un bouton injecté, faute de chemin réel ; l'effet est relu dans l'interface
  (§4-bis.5). La première moitié (absence du contrôle) suit le chemin réel.
- Aucune donnée externe non provisionnable. Les briques écrites n'appellent pas `Assumptions`, mais leurs `standalone`
  traversent `PublishFormMacroTest`, `OpenFormFOMacroTest` et `ValidateSummaryFOMacroTest`, qui en gardent. Depuis le
  tour 4, les 10 classes concernées portent `SkipIsFailureExtension`.

### Nettoyage

Depuis la relecture 1, `FormsNonRegSupport.cleanup` supprime d'abord les fichiers d'export du contexte
(`ctx.exportFileIds`, vide pour les tests qui n'exportent pas) par `FormsExportSupport.deleteExportFiles`, qui ne
valide que l'AdminMessage dont le formulaire poste vers `DoDeleteTemporaryFile.jsp` avec le `file_id` visé.
`MultiviewResponsesSuite` appelle désormais `cleanup(forms, wf)` en `finally` (seule modification de la suite). Les
fichiers 17 et 18 laissés par le rejeu des voisins ont été supprimés le 2026-12-07 à 15 h 27. Les fichiers 1 et 2
(`iterations_csv_625675`, 10 h 37 et 10 h 39) précèdent cette rédaction et restent.

### Exécutions (2026-12-07, une seule date)

Commande : `mvn -o test -pl lutece-e2e-tests -am -Dtest=<Classe> … -Dlutece.base.url=http://localhost:18086/lutece
-Dtest.admin.password.rotate=false`, verdict lu dans `target/surefire-reports/*.txt`.

| classe | verts / exécutions | heures |
| --- | --- | --- |
| `CreateGroupMacroTest` (2 tests) | 3 / 3 | 13 h 53, 13 h 54, 14 h 08 |
| `ModifyGroupMacroTest` (2 tests) | 2 / 2 | 13 h 55, 14 h 08 |
| `RefuseGroupIterationMinAboveMaxMacroTest` | 2 / 2 | 13 h 55, 14 h 08 |
| `SetQuestionsExportableMacroTest` | 2 / 2 | 13 h 55, 14 h 08 |
| `VerifyIterationsFOMacroTest` | 2 / 2 | 13 h 59, 14 h 08 |
| `FillIterationFieldFOMacroTest` | 2 / 2 | 13 h 59, 14 h 08 |
| `RefuseIterationAboveMaxFOMacroTest` | 2 / 2 | 13 h 59, 14 h 08 |
| `RefuseIterationBelowMinFOMacroTest` | 2 / 2 | 13 h 59, 14 h 08 |
| `VerifyIteratedResponseValuesMacroTest` | 2 / 2 | 14 h 02, 14 h 08 |
| `ExportResponsesCsvMacroTest` (asynchrone) | 3 / 3 | 14 h 02, 14 h 08, 14 h 22 |
| `VerifyCsvExportMacroTest` (asynchrone) | 3 / 3 | 14 h 02, 14 h 08, 14 h 22 |
| `RefuseExportWithoutFormFilterMacroTest` | 3 / 3 | 14 h 02, 14 h 08, 14 h 22 |
| `ExportResponsesMacroTest` (CSV et PDF, asynchrone) | 3 / 3 | 14 h 02, 14 h 08, 14 h 22 |

Le calibrage à deux dates (§4-bis.7) reste à faire : un seul jour de passe.

### Contre-épreuves (sonde jetable, supprimée)

Chaque vérification a été appelée sur un état sans l'effet ; toutes ont échoué avec un message lisible, par exemple :
groupe 1..1 vérifié contre 2..4 (`expected: <2..4> but was: <1..1>`) ; question non encore exportable ; groupe 2..4
accepté passé à la vérification du refus (« Le refus doit s'afficher dans #messages_errors_div ») ; ajout forcé sous le
maximum accepté (3 → 4) relu contre 3 ; retrait forcé au-dessus du minimum accepté (4 → 3) relu contre 4 ; saisie en
itération 1 vérifiée en itération 2 ; itérations inversées et itération en trop dans le détail BO ; multivue filtrée
passée à la vérification du refus d'export ; CSV vérifié contre deux réponses ou contre un autre formulaire ; CSV pris
pour un PDF ; CSV aux colonnes regroupées par question (ordre d'avant 83eaa5f3), sans BOM, en ISO-8859-1, séparé par
« , », « Lea » sans accent, en CRLF, ou attendu sur quatre séries de colonnes.

### Voisinage et suites rejouées

- État de départ (13 h 43, avant modification) : `FormsNonRegResponsesSuite` et `FormsNonRegVolumeSuite` vertes,
  avec un export qui ne prouvait rien ; `MultiviewResponsesSuite` ignorée avant l'export
  (`RunWorkflowActionOnResponseMacroTest` : action « Valider » absente, la suite crée l'action « Traiter »).
- Après (14 h 27 à 15 h 03), 19 classes : les 16 classes qui utilisent `CreateGroupMacroTest`, `GroupDataSet`,
  `ModifyGroupMacroTest` ou `GroupModifyDataSet` (dont `FormsDeontologieSuite`), et les 3 suites d'export. 18 vertes,
  `MultiviewResponsesSuite` ignorée au même endroit qu'au départ. L'export y est désormais réel : le fichier est
  produit et compte une ligne par réponse listée (40 pour `FormsNonRegVolumeSuite`, 1 pour
  `FormsNonRegResponsesSuite`). À cette date, la colonne « État » n'était pas assertée. Le fichier de
  `FormsNonRegResponsesSuite` portait « Traite », mais ce n'était qu'une observation. L'assertion est ajoutée à la
  relecture 2 : `ExportDataSet.withState`, « Traite » pour `FormsNonRegResponsesSuite`, vide pour
  `FormsNonRegVolumeSuite`, « Traitee » pour `MultiviewResponsesSuite`.

## Relecture 1 (2026-12-07) : corrections

Verdict de la relecture adversariale : A_CORRIGER. Corrections faites dans le même dossier de travail, sur la même
instance.

### Constats moyens

1. **Refus d'export : chemin réel (corrigé).** `RefuseExportWithoutFormFilterMacroTest` joue désormais le refus
   serveur. Onglet A : multivue filtrée sur le formulaire, menu actif. Onglet B, même session : `id_form=-1`, où le
   filtre vaut -1 et le gabarit refuse déjà. Retour en A, clic « Export CSV ». Le serveur répond dans
   `#messages_errors_div.alert-danger li` : « Veuillez sélectionner un formulaire avant de réaliser une demande
   d'export ». Aucune alerte d'acceptation, ensemble des `file_id` inchangé. Relevé par sonde le 2026-12-07 à
   15 h 28 : fichiers `[23, 2, 1]` avant et après.
2. **`AddIterationFOMacroTest` strict (corrigé).**
   - Groupe : premier groupe répétable du contexte (`iterationMax != 1`, `groupId` résolu) rendu sur la page.
   - Bouton exigé : `button[name=action_addIteration][value=<id d'affichage>]`, d'id `group_add_<G>_<n-1>`. Son
     absence fait échouer, jamais sauter.
   - Après clic : attente du détachement de ce bouton, puis relecture de n+1 fieldsets `fieldset-group_<G>_0..n`
     contigus.
   - Plus d'`Assumptions` ni de pause fixe ; `standalone()` nettoie en `finally`.
3. **Fuite des fichiers d'export (corrigé).** `FormsNonRegSupport.cleanup` supprime d'abord `ctx.exportFileIds`.
   `MultiviewResponsesSuite` est enveloppée dans `try/finally cleanup(forms, wf)`. Fichiers 17 et 18 supprimés à
   15 h 27.
4. **Données discriminantes (corrigé).**
   - Formulaire de provisionnement : « Dossier » avant le groupe, « Observations » après.
   - Réponse Martin : 3 personnes, la date de Petit Léa non renseignée. Réponse Bernard : 2 personnes.
   - `VerifyCsvExportMacroTest` exige deux lignes exactes (trois séries, cellules vides comprises).
   - `VerifyIteratedResponseValuesMacroTest` relit les deux réponses, questions hors groupe comprises.
   - Une valeur décalée d'une colonne échoue (contre-épreuve CE10).

   CSV relevé :

   ```
   "Formulaire";"Créé le";"Modifié le";"État";"Dossier";"Nom (1)";"Prénom (1)";"Date (1)";…;"Date (3)";"Observations";
   "…";"07/12/2026";"07/12/2026";"";"Famille Bernard";"Bernard";"Alice";"30/06/1970";"Robert";"Zoé";"01/12/1999";"";"";"";"Deux personnes";
   "…";"07/12/2026";"07/12/2026";"";"Famille Martin";"Martin";"Charlie";"12/01/1990";"Durand";"Camille";"23/02/1985";"Petit";"Léa";"";"Trois personnes";
   ```

### Constats faibles

- **`ModifyGroupMacroTest`** : un renommage relit les bornes, qui doivent rester celles du contexte (corrigé, CE1).
- **`FillIterationFieldFOMacroTest`** : fieldset exigé égal à `fieldset-group_<ctx.groups[i].groupId>_<k>`. Pour une
  question racine (`IterationFieldDataSet.outsideGroup`), il est exigé hors de tout groupe (corrigé, CE2 et CE3).
- **`FormsExportSupport.deleteExportFiles`** : clique seulement si l'AdminMessage porte un unique
  `form[action*=DoDeleteTemporaryFile.jsp]` dont le `file_id` est le fichier visé (corrigé).
- **Boucle d'attente de l'export** : justifiée dans le code. La génération se fait dans un thread filegenerator, sans
  événement navigateur ; l'état relu fait foi, et un délai dépassé échoue (corrigé).
- **Forçage** : `forceSubmit` est une étape Allure à part, « Forcage a calibrer : poster … par un bouton injecte …
  (hors interface) » (corrigé).
- **Renommages** : `CreateGroupMacroTest.standalone()` devient `standaloneCreateGroup()`, et
  `ExportResponsesMacroTest.standalone()` devient `standaloneExportResponses()` (corrigé).

### Dette restante

- `RemoveIterationFOMacroTest` garde ses `Assumptions`, ses sélecteurs larges (`ITERATION_BLOCK`, libellés) et sa
  pause de 500 ms. Hors du périmètre de la relecture, mais même défaut que celui corrigé dans `AddIterationFO`.
- `FillFieldFOMacroTest` garde `Assumptions` et `contains`. Les bricks de ce flux ne l'utilisent plus.

### Exécutions de la relecture

| classe | verts / exécutions | heures |
| --- | --- | --- |
| `AddIterationFOMacroTest` | 2 / 2 | 2026-12-07 15 h 33-15 h 40, 15 h 51-16 h 04 |
| `RefuseExportWithoutFormFilterMacroTest` | 3 / 3 | 15 h 33-15 h 40, 15 h 51-16 h 04, 16 h 05-16 h 11 |
| `FillIterationFieldFOMacroTest` | 2 / 2 | 15 h 33-15 h 40, 15 h 51-16 h 04 |
| `VerifyIteratedResponseValuesMacroTest` | 2 / 2 | 15 h 33-15 h 40, 15 h 51-16 h 04 |
| `VerifyCsvExportMacroTest` | 3 / 3 | 15 h 33-15 h 40, 15 h 51-16 h 04, 16 h 05-16 h 11 |
| `ModifyGroupMacroTest` (2 tests) | 2 / 2 | 15 h 33-15 h 40, 15 h 51-16 h 04 |
| `CreateGroupMacroTest` (2 tests) | 2 / 2 | 15 h 40-15 h 47, 15 h 51-16 h 04 |
| `ExportResponsesCsvMacroTest` | 3 / 3 | 15 h 40-15 h 47, 15 h 51-16 h 04, 16 h 05-16 h 11 |
| `ExportResponsesMacroTest` (CSV, PDF) | 3 / 3 | 15 h 40-15 h 47, 15 h 51-16 h 04, 16 h 05-16 h 11 |
| `VerifyIterationsFOMacroTest` | 2 / 2 | 15 h 40-15 h 47, 15 h 51-16 h 04 |
| `RefuseIterationAboveMaxFOMacroTest` | 2 / 2 | 15 h 40-15 h 47, 15 h 51-16 h 04 |
| `RefuseIterationBelowMinFOMacroTest` | 2 / 2 | 15 h 40-15 h 47, 15 h 51-16 h 04 |

### Voisins rejoués (2026-12-07 et 2026-12-08)

- Vertes : les 4 classes d'export (troisième passe), `RemoveIterationFOMacroTest`, `IterationSuite`,
  `FormsNonRegDynamicFOSuite`, `FormsNonRegResponsesSuite` et `FormsNonRegVolumeSuite` (ces deux dernières avec un
  export réel).
- **`MultiviewResponsesSuite`** : ignorée au même endroit qu'au départ (action « Valider » absente). Elle passe
  désormais par son `finally cleanup`.
- **`FormsDeontologieSuite`** : un échec dû à une session FO perdue après une interruption de l'exécution, avant
  l'appel à `AddIterationFOMacroTest` ; verte au rejeu suivant (2026-12-08).

## Relecture 2 (2026-12-08) : corrections

Verdict : A_CORRIGER. Tour de correction ciblé.

### Constats corrigés

1. **Réponse plus courte alignée par position (corrigé).**
   - `DossierDataSet.familleMartin()` laisse vide le prénom de Durand, à l'itération 2, intermédiaire
     (`PersonDataSet.durandSansPrenom()`). La date de Petit Léa, à l'itération 3, reste vide.
   - **Rectifié au tour 4 :** ni l'une ni l'autre ne prouve quoi que ce soit. Un texte ou une date vides sont postés
     et enregistrés vides : ni le rangement par position ni le maximum par groupe ne sont éprouvés. Voir « Tour 4 ».
   - Le formulaire FO accepte ce prénom vide : la question n'est pas obligatoire.
   - CSV relevé le 2026-12-08 : `"Famille Martin";"Martin";"Charlie";"12/01/1990";"Durand";"";"23/02/1985";"Petit";"Léa";"";"Trois personnes";`.
   - Une ligne « tassée », où les valeurs glissent à gauche après la cellule vide, fait échouer `VerifyCsvExport`.
     Mais l'export d'avant 2cdff916 n'aurait pas produit cette ligne : la contre-épreuve était synthétique.
   - `VerifyIteratedResponseValues` accepte une ligne `<idPrénom>_1` absente ou vide, et refuse « Camille ».
2. **`ExportResponsesMacroTest` vérifie une valeur (corrigé pour le CSV, dette pour le PDF).**
   - Le provisionnement des `standalone` rend la question exportable. En CSV, la cellule de « Question texte » doit
     valoir la valeur saisie (`VerifyCsvExportMacroTest` sur une colonne et une ligne). La saisie passe par
     `FillIterationFieldFO.outsideGroup`, et non plus par `FillFieldFO`.
   - Appelants : `ExportDataSet.withState(état)` asserte la colonne « État » de chaque ligne. Valeurs : « Traite »
     (`FormsNonRegResponsesSuite`), vide (`FormsNonRegVolumeSuite`), « Traitee » (`MultiviewResponsesSuite`).
   - Un état attendu sur un export PDF est refusé à la construction du jeu.
3. **Standalone de `RefuseExportWithoutFormFilterMacroTest` (corrigé).** Il passe par `IterationFormProvisioning`,
   sans `FillFieldFO` ni ses `Assumptions`.

### Dette (relecture 2, non corrigée)

- Contenu du PDF exporté non lu : seuls `%PDF-` et `%%EOF` sont contrôlés. Il faudrait une bibliothèque d'extraction
  de texte. PDFBox 2.0.29 est disponible dans le dépôt Maven, mais n'est pas une dépendance de `lutece-e2e-tests` : son ajout au
  POM est une décision de projet. Un PDF vide passerait encore.
- `RefuseIterationBelowMinFOMacroTest` : le retrait est forcé sur des itérations vides. Un retrait qui perdrait des
  saisies ne serait pas vu.
- `MultiviewResponsesSuite` n'a pas `@ExtendWith(SkipIsFailureExtension.class)` : son saut (« Valider » absent)
  reste un « skipped ».
- `FormsExportSupport.export` : boucle `waitForTimeout(1000)` (l. 133-155), alors que `page.waitForCondition` ferait
  l'affaire.
- `AddIterationFOMacroTest` : `run(ctx)` sans dataset (groupe choisi implicitement), `standalone()` non unique dans le
  dépôt.
- `SetQuestionsExportableMacroTest` : les questions non visées ne sont pas relues, et un interrupteur coché à tort
  passerait.
- Calibrage à deux dates (§4-bis.7) : le rejeu du relecteur du 2026-12-08 (9 h 57-10 h 41) peut servir de seconde
  date face aux passes du 2026-12-07.

### Exécutions et contre-épreuves de la relecture 2 (2026-12-08)


| classe | verts / exécutions | heures |
| --- | --- | --- |
| `VerifyCsvExportMacroTest` | 3 / 3 | 11 h 51-11 h 58, 12 h 01-12 h 14, 12 h 14-12 h 25 |
| `VerifyIteratedResponseValuesMacroTest` | 2 / 2 | 11 h 51-11 h 58, 12 h 01-12 h 14 |
| `ExportResponsesCsvMacroTest` | 3 / 3 | mêmes trois lots |
| `ExportResponsesMacroTest` (CSV, PDF) | 3 / 3 | mêmes trois lots |
| `RefuseExportWithoutFormFilterMacroTest` | 3 / 3 | mêmes trois lots |
| `FormsNonRegResponsesSuite` (état « Traite » asserté) | 2 / 2 | 12 h 01-12 h 14, 12 h 14-12 h 25 |
| `FormsNonRegVolumeSuite` (état vide asserté, 40 lignes) | 2 / 2 | 12 h 01-12 h 14, 12 h 14-12 h 25 |
| `IterationSuite` | 2 / 2 | 12 h 01-12 h 14, 12 h 14-12 h 25 |
| `MultiviewResponsesSuite` | 0 vert, 2 ignorées | saut préexistant (« Valider » absent), avant l'export : son assertion d'état n'est pas jouée |

Contre-épreuves (sonde jetable, supprimée, 2026-12-08 11 h 58-12 h 00), toutes en échec lisible :

- état attendu sur un PDF refusé à la construction ;
- détail : « Camille » attendu pour le prénom vide de Durand (`765_1 : Prénom = (attendu Camille)`) ;
- « Traite » attendu sur un export sans workflow (`expected: <[Traite, Traite]> but was: <[, ]>`) ;
- ligne Martin tassée à gauche après le prénom vide (« 0 ligne(s) ») ;
- cellule de la question différente de la valeur saisie ;
- CSV sans la colonne de la question, cas d'une question non exportable (différence d'en-tête).

Deux fichiers témoins bien formés passent la même vérification : la contre-épreuve ne tient qu'à l'écart introduit.

## Tour 4 (2026-12-08) : corrections après la relecture ciblée du tour 3

Verdict de la relecture : A_CORRIGER (1 haut, 3 moyens, 1 bas). Tour complet.

### Exploration préalable (sondes jetables, supprimées)

- **Case à cocher non cochée.**
  - Balisage : `input[type=checkbox]` nommé `nIt<k>_attribute<id>`, de valeur l'id du choix et de libellé « Oui ».
  - Rien n'est posté pour une case décochée, sauf `displayed_questions=<id>_<k>`.
  - En BO, le détail montre la ligne `<id>_<k>` vide.
  - Code lu :
    - `AbstractEntryTypeCheckBox.getResponseData` (genericattributes, l. 131-175) enregistre une réponse **sans
      choix** ;
    - `CSVDataLine.responseToIterationsStrings` (forms, l. 94) en tire une liste **vide** ;
    - `FormResponseCsvExport` (l. 128-141) ignore les listes vides.
  - Avant 2cdff916 (LUT-34970), `listResponse.add` rangeait donc la valeur suivante dans la colonne de gauche. Depuis,
    `listResponse.set(nIteration, …)` la range à sa position.
  - Un texte ou une date vides donnent au contraire une liste à un élément vide. Ils n'ont jamais éprouvé ce
    rangement : les preuves « Durand sans prénom » et « Petit sans date » des tours 2 et 3 étaient sans portée.
- **Maximum par groupe.**
  - `FormService.saveFormQuestionResponse` crée une ligne `forms_question_response` pour **chaque** question
    affichée, à chaque itération, même sans valeur.
  - `CSVHeader.getMaxIterations` (l. 178-191) prend `MAX(iteration_number)` question par question, puis le maximum du
    groupe.
  - Une question du groupe n'a donc pas de ligne à une itération que si elle n'existait pas lors de la réponse. D'où
    la case « Allergie » ajoutée **après** la réponse Martin (3 personnes). Son maximum propre est 2 (Bernard).
  - « Allergie (3) » n'existe que par le maximum du groupe.
- **Session FO.**
  - La session XPage garde l'arbre d'étape chargé.
  - Une question ajoutée après une première réponse n'est rendue qu'après `init=true` : 0 case sans, 2 avec.
  - Le lien du formulaire dans la liste FO (`list_forms.html`) porte `init=true`. `IterationFormProvisioning.submit`
    suit désormais ce lien, lu dans le DOM, au lieu d'`OpenFormFOMacroTest`. D'abord par une méthode privée
    (`openFromFormsList`), puis, le même jour, par la brique `OpenFormNewEntryFOMacroTest` (voir plus bas).

### Constats

1. **[haute] Retour au rangement en fin de liste non détecté : corrigé, avec une réserve.**
   - `PersonDataSet` a un quatrième champ, `allergie` (« » ou « Oui »).
   - `DossierDataSet.familleBernard()` : Bernard Alice, case décochée (itération 1), puis Robert Zoé, case cochée
     (itération 2).
   - Lignes et en-tête attendus calculés par `DossierDataSet.csvCells/csvHeaders` sur `PersonDataSet.QUESTIONS` :
     `Allergie (1) = ""`, `Allergie (2) = "Oui"`.
   - Fichiers touchés : `IterationFormProvisioning` (`addAllergie`, `submitMartinThenBernard`), `VerifyCsvExport` et
     `VerifyIteratedResponseValues` (standalones), et `FillIterationFieldFO`, qui coche une case dont le libellé égale
     le choix et relit la liste des cases cochées.
   - **Réserve :** l'itération vide est la **première** de Bernard, pas une itération intermédiaire, car Bernard n'a
     que 2 personnes. Pour le rangement, l'effet est le même : avec `add`, « Oui » glisse dans `Allergie (1)`.
   - Une réponse sans choix est enregistrée, mais seule compte la liste d'export vide.
2. **[moyenne] Maximum par groupe : corrigé.**
   - « Allergie » est ajoutée après la réponse Martin à 3 personnes. Elle n'a aucune ligne à l'itération 3.
   - L'en-tête exact attendu contient `Allergie (3)`, cellule vide pour les deux réponses.
   - Un calcul question par question l'omettrait.
3. **[moyenne] Saut silencieux dans les standalones : corrigé.**
   - `@ExtendWith(SkipIsFailureExtension.class)` est posé sur les 10 classes du lot dont le standalone traverse une
     brique à `Assumptions` (`PublishForm:54`, `OpenFormFO:53`, `ValidateSummaryFO:56`) :
     - `AddIterationFO`, `VerifyIterationsFO`, `RefuseIterationAboveMaxFO`, `RefuseIterationBelowMinFO` ;
     - `FillIterationFieldFO`, `VerifyIteratedResponseValues` ;
     - `ExportResponsesCsv`, `VerifyCsvExport`, `RefuseExportWithoutFormFilter`, `ExportResponsesMacroTest`.
   - Elle n'est pas posée sur `CreateGroup`, `ModifyGroup`, `RefuseGroupIterationMinAboveMax` et
     `SetQuestionsExportable`, dont les standalones ne traversent aucune `Assumptions`.
   - Les 3 briques existantes ne sont pas modifiées.
   - Les phrases « aucun `Assumptions` » de l'inventaire sont rectifiées.
4. **[moyenne] Standalone d'`ExportResponsesCsv` sans valeur : corrigé.**
   - Questions exportables, réponse Martin, ajout d'« Allergie » exportable.
   - Export avec état attendu vide, puis `VerifyCsvExport` sur `CsvExportDataSet.of(3, familleMartin())` : en-tête
     exact et chaque cellule.
5. **[basse] Libellés Allure.**
   - `FillIterationFieldFO` : **corrigé**. Le pas est renommé à l'exécution, en « Renseigner 'Q' (hors groupe) » ou
     « Renseigner 'Q' dans l'iteration k ».
     - Relevé dans `target/allure-results` : « (hors groupe) » dans chaque exécution depuis 13 h 46.
     - L'ancien libellé n'apparaît plus après 12 h 35, avant la correction.
   - `MoveQuestionMacroTest` « Deplacer la question N vers l'etape 0 » : **dette**.
     - La brique est existante et partagée par 12 autres classes. Le libellé fait partie de l'historique Allure.
     - Le changer imposerait le rejeu de tous ses appelants.
     - Le libellé est exact, mais incomplet : il ne nomme ni le groupe d'arrivée ni le titre.

### Dette (tour 4)

- Libellé `MoveQuestionMacroTest` (ci-dessus).
- Contenu du PDF non lu (inchangé, voir relecture 2).
- L'itération vide d'« Allergie » est la première de Bernard, pas une itération intermédiaire. Une famille à 3
  personnes, avec la case décochée au milieu, couvrirait les deux cas. Elle allongerait toutes les soumissions.
- `MultiviewResponsesSuite` : saut préexistant (« Valider » absent), toujours « skipped ».

### Contre-épreuves du tour 4 (sonde jetable `TmpContreEpreuvesTour4Probe`, 2026-12-08 14 h 03-14 h 06, supprimée)

Méthode `parcours`, verte : chaque contre-épreuve y a échoué comme attendu.

- **CE1** : case cochée à l'itération 2 seulement, vérifiée à l'itération 1. Résultat : `Cases cochees de 'Allergie',
  iteration 1 ==> expected: <[Oui]> but was: <[]>`.
- **CE2** : choix « Non » inexistant. Résultat : `Une seule case 'Non' attendue pour nIt0_attribute910 : [] ==>
  expected: <1> but was: <0>`.
- **CE3** : détail BO de Bernard, avec « Oui » attendu à l'itération 1. Résultat : `Ecarts du detail de la reponse
  480 : [910_0 : Allergie = (attendu Allergie = Oui), 910_1 : Allergie = Oui (attendu Allergie = )]`.
- **Relevé du CSV réel** : pour Bernard, `Allergie (1) = ''`, `Allergie (2) = 'Oui'`, `Allergie (3) = ''`.
- **CE4** : ligne Bernard tassée, « Oui » en `Allergie (1)`, comme l'export d'avant 2cdff916. Résultat : `0 ligne(s)
  [] pour [Famille Bernard, Bernard, Alice, 30/06/1970, Oui, Robert, …]`.
- **CE5** : en-tête sans `Allergie (3)`, maximum question par question. Résultat : `En-tete du CSV … expected: <[…
  Date (3), Observations]> but was: <[… Date (3), Allergie (3), Observations]>`.

Méthodes `sautDirect` et `sautPublication`, **rouges** comme attendu.

- `Assumptions.assumeTrue(false)` donne `AssertionFailedError: Brique abandonnee dans une suite de non-regression
  (skip interdit)`.
- Un vrai saut de `PublishFormMacroTest:54`, titre absent de la liste FO, est changé en échec de la même façon.

### Exécutions du tour 4 (2026-12-08)


| classe | verts / exécutions | heures |
| --- | --- | --- |
| `VerifyCsvExportMacroTest` | 3 / 4 | rouge 13 h 44-13 h 50 (question ajoutée non rendue sans `init=true`, voir exploration), puis vert 13 h 56-14 h 03, 14 h 14-14 h 47, 14 h 47-15 h 17 |
| `VerifyIteratedResponseValuesMacroTest` | 3 / 4 | mêmes lots |
| `ExportResponsesCsvMacroTest` | 4 / 4 | 13 h 44-13 h 50, 13 h 56-14 h 03, 14 h 14-14 h 47, 14 h 47-15 h 17 |
| `FillIterationFieldFOMacroTest` | 4 / 4 | 13 h 44-13 h 50, 14 h 06-14 h 14, 14 h 14-14 h 47, 14 h 47-15 h 17 |
| `RefuseExportWithoutFormFilterMacroTest` | 3 / 3 | 13 h 56-14 h 03, 14 h 14-14 h 47, 14 h 47-15 h 17 |
| `AddIterationFO`, `VerifyIterationsFO`, `RefuseIterationAboveMaxFO`, `RefuseIterationBelowMinFO`, `ExportResponsesMacroTest` (CSV, PDF) | 3 / 3 chacune | 14 h 06-14 h 14, 14 h 14-14 h 47, 14 h 47-15 h 17 |
| `RemoveIterationFOMacroTest` (voisine, appelle `AddIterationFO`) | 2 / 2 | 14 h 14-14 h 47, 14 h 47-15 h 17 |
| `IterationSuite`, `FormsNonRegResponsesSuite`, `FormsNonRegVolumeSuite`, `FormsDeontologieSuite`, `FormsNonRegDynamicFOSuite` | 2 / 2 chacune | 14 h 14-14 h 47, 14 h 47-15 h 17 |
| `MultiviewResponsesSuite` | 0 vert, 2 ignorées | saut préexistant (« Valider » absent, `RunWorkflowActionOnResponseMacroTest:91`), avant l'export |

Aucun skip dans les classes du lot. Rapports surefire des deux passes finales copiés hors du dépôt (`sf4-redacteur/`).

## Brique ajoutée hors inventaire (2026-12-08) : `OpenFormNewEntryFOMacroTest`

Elle remplace la méthode privée `IterationFormProvisioning.openFromFormsList`, désormais supprimée, et
le raccourci du fragment `RegroupementIteratifScenario.deposerSurLeFormulaireModifie`. Ce fragment appelle maintenant
les briques suivantes :

- ouverture en nouvelle saisie ;
- `VerifyIterationsFO(2, ajout, sans retrait)` ;
- ajouts d'itérations si le dossier dépasse le minimum ;
- `FillIterationFieldFO` pour chaque champ du dossier ;
- `GoToSummaryFO`, `ValidateSummaryFO` ;
- `VerifyResponseRecorded(1)`, dont l'id de la réponse est renvoyé.

Le Javadoc de `RegroupementIterationsCsvSuite` ne parle plus de raccourci.

### Exploration (sonde jetable, 2026-12-08 16 h 11, supprimée)

- **Marquage FO.** Chaque question rendue porte un bloc `display_field_<question>_<itération>` :
  - itération 0 pour une question hors groupe ;
  - de 0 à min-1 pour une question de groupe, à l'ouverture.
- **Sans `init`, la session est reprise.**
  - Après un ajout d'itération puis l'ajout de « Allergie », `OpenFormFO` rend toujours 3 itérations et aucun bloc
    « Allergie ».
  - Avec `init=true`, les blocs « Allergie » sont rendus et le groupe revient à 2 itérations.
- **Formulaire vierge : non asserté.** Une saisie postée par un ajout d'itération n'est pas conservée, même sans
  `init`. Un tel contrôle ne distinguerait rien.
- **Formulaire jamais publié.** `FormDataSet.defaults()` le rend disponible dès « today » : il figure dans la liste FO
  et s'ouvre. Seul un formulaire dépublié n'a pas de lien.

### Exécutions (2026-12-08)


| classe | verts / exécutions | heures |
| --- | --- | --- |
| `OpenFormNewEntryFOMacroTest` | 3 / 3 | 16 h 15-16 h 17, 16 h 23-16 h 35, 16 h 35-16 h 47 |
| `VerifyCsvExport`, `VerifyIteratedResponseValues`, `ExportResponsesCsv`, `RefuseExportWithoutFormFilter` | 2 / 2 chacune | 16 h 23-16 h 35, 16 h 35-16 h 47 |
| `RegroupementIterationsCsvSuite` | 2 / 2 | 16 h 23-16 h 35, 16 h 35-16 h 47 |

L'arbre Allure de la suite montre, sous « Deposer … 'Famille Bernard' sur le formulaire modifie (nouvelle saisie) » :
« Ouvrir le formulaire en front-office pour une nouvelle saisie », avec les blocs attendus et rendus en pièce jointe,
puis « Verifier les iterations du groupe 0 en front office ».

### Contre-épreuves (sonde jetable, 16 h 18-16 h 23, supprimée)

Chacune appelle la vérification de la brique sur une page ouverte par `OpenFormFO`, sans `init` :

- **Même cas que le standalone.** Résultat : `expected <{…, 1279=[0, 1], …, 1283=[0, 1]}> but was <{…, 1279=[0, 1, 2],
  …}>`. La case 1283 est absente et le groupe a 3 itérations.
- **Itérations seules.** Résultat : `expected … 1283=[0, 1] but was … 1283=[0, 1, 2]`.
- **Question ajoutée seule (« Remarque »).** Résultat : `expected … 1284=[0, 1]`, clé absente du rendu.
- **Formulaire dépublié.** Résultat : « Un seul lien vers le formulaire 308 attendu dans la liste FO des formulaires
  (publie ?) : [...] ==> expected: <1> but was: <0> ». C'est un échec, pas un saut.

Contrôles positifs : la brique repasse au vert après chaque contre-épreuve.
