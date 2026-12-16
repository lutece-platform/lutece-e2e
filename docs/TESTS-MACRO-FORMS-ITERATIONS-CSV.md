# Tests macro Forms : regroupement itératif et export CSV

Recette e2e de deux correctifs de plugin-forms sur l'export CSV des groupes répétables :

- **LUT-35161** (83eaa5f3, « CSV export keeps iteration order »).
  - Avant : l'export regroupait les colonnes par question (`Nom (1);Nom (2);Nom (3);Prénom (1)…`).
  - Après : il les range itération par itération (`Nom (1);Prénom (1);Date (1);Nom (2)…`).
- **LUT-34970** (2cdff916). La valeur d'une itération reste dans la colonne de cette itération, même quand une itération
  précédente n'a pas de réponse.

L'export PDF n'est pas concerné par ces correctifs.

## Instance de référence

| | |
| --- | --- |
| Instance | banc lpe2e sur plugin-forms upstream `develop` 918762d9 (contient 83eaa5f3 et 2cdff916), admin / adminadmin |
| Autres | `lutece-core-8.1.0-SNAPSHOT`, `plugin-filegenerator-3.1.0-SNAPSHOT`, `plugin-genericattributes-3.2.0-SNAPSHOT` |
| Droits | `VIEW_TEMP_FILES` (« Mes demandes de fichiers ») vient du seed `e2e/harness/db/seed-forms.sql`, qui donne à l'admin tous les droits déclarés |
| Configuration | `forms.export.csv.zip=true` (`WEB-INF/conf/plugins/forms.properties`) : l'export arrive en zip à une entrée `.csv`. Les briques acceptent aussi un `.csv` nu |

## Écrans relevés

### Configuration BO

| écran | action | sélecteurs | succès / refus | brique |
| --- | --- | --- | --- | --- |
| `ManageQuestions.jsp?view=createGroup&id_step=S` | créer un groupe répétable 2..4 | `#group-title` ; accordéon `button[data-bs-target='#iterate_groupChild']` ; `#iterationMin`, `#iterationMax` ; `button[name='action_createGroup']` | toast « Groupe créé » ; bornes relues sur `view=modifyGroup` | `CreateGroupMacroTest` |
| même écran | refus : minimum > maximum (5 / 4) | mêmes champs | `#messages_errors_div.alert-danger` : « Le nombre d'itération minimum ne peut pas être supérieur au nombre d'itération maximum » | `RefuseGroupIterationMinAboveMaxMacroTest` |
| `view=modifyGroup&id_step=S&id_group=G` | modifier titre et bornes | `#iterationMin`, `#iterationMax`, `button[name='action_modifyGroup']` | toast « Groupe modifié » ; bornes relues | `ModifyGroupMacroTest` |
| `view=moveComposite` | ranger les questions dans le groupe, dans l'ordre | (brique existante) | (brique existante) | `MoveQuestionMacroTest` (`toGroup`) |
| `ManageFormExport.jsp?view=manageExport&id_form=F`, onglet `#export-2` | rendre des questions exportables | interrupteur `#exportable_<idQuestion>` | interrupteurs cochés après rechargement | `SetQuestionsExportableMacroTest` |

Points à connaître :

- Le refus min > max vient de `AbstractFormQuestionJspBean.java:848` : `getIterationMax() != 0 && min > max`. Un
  maximum à 0 (illimité) n'est jamais refusé.
- L'`id_group`, lu sur le lien `view=modifyGroup`, n'est pas l'id d'affichage gardé dans `ctx.groups` : les deux sont
  résolus.
- **Une question créée en BO n'est pas exportable par défaut.** Sans `SetQuestionsExportable`, le CSV ne porte que les 4
  colonnes communes.

### Soumission FO

Le formulaire s'ouvre sur `Portal.jsp?page=forms&view=stepView&id_form=F`.

- Chaque itération est un `fieldset.step-group-item` d'id `fieldset-group_<G>_<k>`, avec k à partir de 0.
- Chaque champ s'appelle `nIt<k>_attribute<idQuestion>`.

| action | sélecteurs | brique |
| --- | --- | --- |
| ouvrir pour une nouvelle saisie | lien de `Portal.jsp?page=forms&view=listForm` portant `init=true` | `OpenFormNewEntryFOMacroTest` |
| constater itérations et contrôles | ajout `button#group_add_<G>_<dernier k>[name='action_addIteration']`, dans la dernière itération seulement ; retrait `button[name='action_removeIteration'][value='<G>_<k>']` | `VerifyIterationsFOMacroTest` |
| ajouter une itération | `button[name='action_addIteration'][value=<id d'affichage>]` | `AddIterationFOMacroTest` |
| refus au-delà du maximum | absence du bouton d'ajout | `RefuseIterationAboveMaxFOMacroTest` |
| refus sous le minimum | absence de tout bouton de retrait | `RefuseIterationBelowMinFOMacroTest` |
| renseigner un champ d'une itération | texte : `#nIt<k>_attribute<id>`. Date : champ visible tapé en chiffres, qui alimente le champ caché `#nIt<k>_attribute<id>_hidden`. Case à cocher : case dont le libellé égale le choix | `FillIterationFieldFOMacroTest` |

Règles et pièges :

- Les refus FO sont silencieux, par absence du contrôle (`CompositeGroupDisplay.java:380` et `:437`).
- Les boutons d'itération ont un libellé vide : on les vise par `name` ou `id`.
- **Sans `init=true`, la session XPage reprend l'arbre déjà chargé.** Une question ajoutée en BO après une première
  ouverture n'est pas rendue, et le nombre d'itérations de la session est conservé. Après une modification du
  formulaire, il faut ouvrir avec `OpenFormNewEntryFO`, jamais avec `OpenFormFO`.
- `AddIterationFO` est à appeler **avant** toute saisie : la page est rechargée.

### Contrôle BO et export CSV

| écran | action | sélecteurs | succès / refus | brique |
| --- | --- | --- | --- | --- |
| `ManageDirectoryFormResponseDetails.jsp?view=view_form_response_details&id_form_response=N` | relire les valeurs itération par itération | `#steps-content li[data-display-control='<idQuestion>_<k>']` | titre et valeur de chaque ligne | `VerifyIteratedResponseValuesMacroTest` |
| `MultiviewForms.jsp`, filtrée sur le formulaire | lancer l'export CSV | `#btn_export`, puis `button[data-format-export='forms.csvExport']` | `.alert-success` : « Votre demande est en cours de traitement… » | `ExportResponsesCsvMacroTest` |
| `jsp/admin/plugins/filegenerator/ManageMyFiles.jsp` | récupérer le fichier | nouvelle ligne repérée par différence des `file_id` ; lien de téléchargement de la même ligne | « Génération terminée », « Export des réponses au format CSV » | `ExportResponsesCsvMacroTest` |
| fichier extrait | vérifier en-tête et lignes | voir « Format CSV » | | `VerifyCsvExportMacroTest` |
| multivue, filtre formulaire à -1 dans la même session | refus : exporter sans formulaire | onglet A filtré, onglet B `id_form=-1`, puis clic « Export CSV » dans A | `#messages_errors_div.alert-danger` : « Veuillez sélectionner un formulaire avant de réaliser une demande d'export » ; aucun nouveau fichier | `RefuseExportWithoutFormFilterMacroTest` |

L'export est **asynchrone** (filegenerator) : la brique relit « Mes demandes de fichiers » jusqu'à la fin de la
génération, avec un délai borné. `VerifyResponseValuesMacroTest`, qui indexe par titre de question, échoue sur une
réponse itérée : c'est pourquoi `VerifyIteratedResponseValuesMacroTest` indexe par `data-display-control`.

## Format CSV

- Encodage UTF-8 **avec BOM**, séparateur `;`, chaque cellule entre guillemets, un `;` en fin de ligne, fin de ligne LF.
- Colonnes communes : `Formulaire`, `Créé le`, `Modifié le`, `État` (vide sans workflow).
- Les colonnes itérées s'écrivent `<titre> (<k+1>)`, une série par itération. Le nombre de séries est le maximum des
  itérations enregistrées, question par question, porté ensuite au maximum du groupe (`CSVHeader.getMaxIterations`).
  Ce n'est pas le maximum autorisé par le groupe.
- Les lignes sortent de la plus récente à la plus ancienne, sans id de réponse : une ligne se repère par son contenu.

Données du scénario, colonnes communes omises :

```
Dossier;Nom (1);Prénom (1);Date (1);Allergie (1);Nom (2);Prénom (2);Date (2);Allergie (2);Nom (3);Prénom (3);Date (3);Allergie (3);Observations
Famille Bernard;Bernard;Alice;30/06/1970;"";Robert;Zoé;01/12/1999;Oui;"";"";"";"";Deux personnes
Famille Martin;Martin;Charlie;12/01/1990;"";Durand;"";23/02/1985;"";Petit;Léa;"";"";Trois personnes
```

## Ce que les données doivent éprouver

- **Ordre par itération (LUT-35161).** L'en-tête est comparé à l'égalité stricte. Avec l'ancien ordre, le test
  échoue.
- **Alignement d'une itération sans réponse (LUT-34970).**
  - Un texte ou une date laissés vides sont postés et enregistrés vides : ils gardent leur colonne même avec l'ancien
    code, et ne prouvent rien.
  - Seule une question qui n'enregistre **aucune** valeur exportable décale les colonnes suivantes. C'est le cas d'une
    case à cocher décochée (`AbstractEntryTypeCheckBox.getResponseData`, puis `CSVDataLine.responseToIterationsStrings`
    rend une liste vide) ou d'un fichier absent.
  - D'où la case « Allergie » de Bernard : décochée à l'itération 1, cochée à l'itération 2. Avec l'ancien rangement
    en fin de liste, « Oui » glisserait dans `Allergie (1)`.
- **Maximum par groupe.** « Allergie » est ajoutée au groupe **après** la réponse Martin (3 personnes). Elle n'a donc
  aucune ligne à l'itération 3. `Allergie (3)` n'existe que par le maximum du groupe : un calcul question par question
  l'omettrait.

## Catalogue des briques

| brique | dataset | effet prouvé | écrit dans le ctx |
| --- | --- | --- | --- |
| `CreateGroupMacroTest` (évolution) | `GroupDataSet.repeatable(title, min, max)` | groupe nouveau, titre relu, bornes relues sur `view=modifyGroup` (pour tous les appelants) | `groups[]` avec `groupId`, `iterationMin`, `iterationMax` |
| `ModifyGroupMacroTest` (évolution) | `GroupModifyDataSet.of(i, titre)` / `iterations(i, min, max)` | titre et bornes relus, y compris après un simple renommage | `groups[].title`, bornes |
| `RefuseGroupIterationMinAboveMaxMacroTest` (négative) | `GroupDataSet.repeatable(t, 5, 4)` | message exact, retour sur `view=createGroup`, aucun groupe créé | rien |
| `SetQuestionsExportableMacroTest` | `ExportableQuestionsDataSet.of(titres…)` | interrupteurs cochés après rechargement | rien |
| `VerifyIterationsFOMacroTest` | `IterationStateDataSet.of(n, ajout, retrait)` / `onGroup(i)` | nombre exact de blocs contigus, légendes, présence exacte des boutons d'ajout et de retrait | rien |
| `AddIterationFOMacroTest` (évolution) | — (premier groupe répétable du contexte rendu) | bouton exigé (absent : échec, pas saut), puis n+1 blocs contigus | rien |
| `RefuseIterationAboveMaxFOMacroTest` (négative) | `IterationStateDataSet.of(4, false, true)` | absence du bouton d'ajout ; puis ajout forcé (**à calibrer**) : toujours 4 itérations | rien |
| `RefuseIterationBelowMinFOMacroTest` (négative) | `IterationStateDataSet.of(2, true, false)` | absence de bouton de retrait ; puis retrait forcé (**à calibrer**) : toujours 2 itérations | rien |
| `FillIterationFieldFOMacroTest` | `IterationFieldDataSet.of(question, itération, valeur)` / `outsideGroup` / `onGroup` | champ dans exactement le bloc attendu (ou hors de tout groupe) ; valeur relue ; date : champ caché soumis ; case : cases cochées égales au choix | rien |
| `OpenFormNewEntryFOMacroTest` | — | lien `init=true` de la liste FO ; formulaire et étape initiale ; blocs `display_field_<question>_<itération>` égaux à la structure relue en BO | rien |
| `VerifyIteratedResponseValuesMacroTest` | `DossierDataSet.familleMartin()` / `familleBernard()` | chaque ligne `<id>_<k>` du détail BO de `ctx.lastResponseId` : titre et valeur exacts ; aucune autre ligne de ces questions | rien |
| `ExportResponsesCsvMacroTest` | `ExportDataSet.csv()` + `withState(état)` / `withTimeoutSeconds` | fichier nouveau (différence des `file_id`), génération terminée, téléchargé ; une ligne par réponse listée ; colonne « État » | `lastExportedCsv`, `exportFileIds` |
| `VerifyCsvExportMacroTest` | `CsvExportDataSet.of(séries, DossierDataSet…)` + `withState` | format strict ; en-tête exact ; autant de lignes que de dossiers, chacune égale cellule par cellule à une ligne distincte | rien |
| `RefuseExportWithoutFormFilterMacroTest` (négative) | `ExportDataSet.csv()` / `pdf()` | message serveur `forms.export.error.filter` (`MultiviewFormsJspBean.java:372-386`), aucune acceptation, aucun nouveau fichier | rien |
| `ExportResponsesMacroTest` (renforcée) | `ExportDataSet.csv()` / `pdf()` | CSV : délègue à `ExportResponsesCsvMacroTest`, valeur relue dans la cellule ; PDF : fichier nouveau, `%PDF-` en tête et `%%EOF` en fin | `exportFileIds` (CSV : aussi `lastExportedCsv`) |

Avant ce lot, `ExportResponsesMacroTest` **ne prouvait rien**. Elle cliquait le premier contrôle « Exporter », qui ne
fait qu'ouvrir le menu, avalait l'échec du clic, puis passait dès que l'URL contenait « forms ». Les suites qui
l'utilisent produisent désormais un vrai export et vérifient la colonne « État » :

- `FormsNonRegResponsesSuite` : « Traite » ;
- `FormsNonRegVolumeSuite` : vide ;
- `MultiviewResponsesSuite` : « Traitee ».

Code partagé :

- **`FormsExportSupport`** : export filegenerator, lecteur CSV strict, suppression des fichiers d'export.
- **`IterationFormProvisioning`** : provisionnement des `standalone`, pas une brique.
  - Formulaire : « Dossier », groupe « Personnes » (Nom, Prénom, Date ; 2 à 4 itérations), « Observations ».
  - `addAllergie` ajoute ensuite au groupe la case à cocher.
- **`FormsContext`** : nouveaux champs `GroupRef.groupId`, `GroupRef.iterationMin`, `GroupRef.iterationMax`,
  `lastExportedCsv` et `exportFileIds`.
- **`FormsNonRegSupport.cleanup`** : supprime d'abord les fichiers d'export du contexte. `MultiviewResponsesSuite`
  l'appelle désormais en `finally`.

Les `standalone` qui traversent une brique existante à `Assumptions` portent `@ExtendWith(SkipIsFailureExtension.class)` :
un saut y devient un échec. Les briques concernées sont `PublishFormMacroTest`, `OpenFormFOMacroTest` et
`ValidateSummaryFOMacroTest`.

## Scénario : `RegroupementIterationsCsvSuite`

Fragment `macro/scenarios/RegroupementIteratifScenario`. Le scénario enchaîne :

1. **Construire le formulaire.** `CreateForm` → `CreateStep(finalStep)` → `AddQuestion` ×5 (Dossier, Nom, Prénom,
   Date, Observations) → `VerifyQuestionsListed` → `CreateGroup(repeatable(« Personnes », 2, 4))` →
   `MoveQuestion.toGroup` ×3 → `MoveQuestion.toStep` (Observations) → `SetQuestionsExportable` → `PublishForm`.
2. **Déposer la réponse Martin.** `OpenFormFO` → `VerifyIterationsFO(2, ajout, sans retrait)` → `AddIterationFO` →
   `VerifyIterationsFO(3, ajout, retrait)` → `FillIterationFieldFO` pour chaque champ → `GoToSummaryFO` →
   `ValidateSummaryFO` → `VerifyResponseRecorded(1)`.
3. **Ajouter la case « Allergie ».** `AddQuestion(CHECKBOX)` → `AddQuestionChoices(« Oui »)` → `MoveQuestion.toGroup` →
   `SetQuestionsExportable`.
4. **Déposer la réponse Bernard.** `OpenFormNewEntryFO` → `VerifyIterationsFO(2, ajout, sans retrait)` →
   `FillIterationFieldFO` pour chaque champ → `GoToSummaryFO` → `ValidateSummaryFO` → `VerifyResponseRecorded(1)`.
5. **Vérifier le détail BO.** `VerifyIteratedResponseValues`, pour Martin puis pour Bernard.
6. **Exporter et vérifier le CSV.** `ExportResponsesCsv` → `VerifyCsvExport(CsvExportDataSet.of(3, martin, bernard))`.
7. **Nettoyer en `finally`.** Les fichiers d'export, puis le formulaire.

```
mvn -o test -pl lutece-e2e-tests -am -Dtest='RegroupementIterationsCsvSuite' -Dsurefire.failIfNoSpecifiedTests=false \
  -Dlutece.base.url=<baseUrl> -Dtest.headless=true -Dtest.timeout=60000
```

Durée : environ 2 minutes.

## Vérification

- Chaque brique a été jouée verte au moins deux fois, entre le 2026-12-07 et le 2026-12-08.
- La suite et les classes voisines qui utilisent le code partagé modifié ont été rejouées vertes. C'est le cas de
  `IterationSuite`, `FormsNonRegResponsesSuite`, `FormsNonRegVolumeSuite`, `FormsDeontologieSuite`,
  `FormsNonRegDynamicFOSuite` et `RemoveIterationFOMacroTest`.
- `MultiviewResponsesSuite` reste sautée, comme avant ce lot : l'action « Valider » est absente
  (`RunWorkflowActionOnResponseMacroTest:91`), avant l'export. Levé le 2026-12-16 : la suite déclenche l'action
  « Traiter » qu'elle crée, via `ProcessWorkflowActionMacroTest`, et joue l'export jusqu'au bout.

Chaque assertion d'effet a été appelée sur un état sans l'effet, et toutes ont échoué avec un message lisible. Parmi
ces contre-épreuves :

- CSV aux colonnes rangées par question (ordre d'avant 83eaa5f3) ;
- ligne Bernard avec « Oui » en `Allergie (1)` (rangement d'avant 2cdff916) ;
- en-tête sans `Allergie (3)` ;
- CSV sans BOM, en ISO-8859-1 ou en CRLF ;
- valeur décalée d'une colonne ;
- détail BO aux itérations inversées ;
- groupe 1..1 vérifié contre 2..4 ;
- refus vérifié après une création acceptée ;
- formulaire ouvert sans `init=true` après l'ajout d'une question ;
- saut d'une brique traversée, changé en échec.

## Points ouverts

À calibrer :

- `RefuseIterationAboveMaxFOMacroTest` et `RefuseIterationBelowMinFOMacroTest`. Le refus **serveur** est éprouvé par
  un bouton injecté, faute de chemin réel. L'étape Allure le dit : « Forcage a calibrer ». L'absence du contrôle,
  elle, suit le chemin réel.
- Calibrage sur deux dates (§4-bis.7) : les passes du 2026-12-07 et du 2026-12-08 peuvent servir de base.

Dette :

- **Contenu du PDF non lu.** Seuls `%PDF-` et `%%EOF` sont contrôlés. Il faudrait une bibliothèque d'extraction, par
  exemple PDFBox, qui n'est pas une dépendance de `lutece-e2e-tests`.
- **Itération vide d'« Allergie »** : c'est la première de Bernard, pas une itération intermédiaire. L'effet sur le
  rangement est le même.
- **`OpenFormNewEntryFOMacroTest`** prouve la structure rendue, pas un formulaire vierge.
- **`RefuseIterationBelowMinFOMacroTest`** force le retrait sur des itérations vides.
- **`SetQuestionsExportableMacroTest`** ne relit pas les questions non visées.
- **`FormsExportSupport`** attend la génération par une boucle bornée (`waitForTimeout`), faute de signal côté
  navigateur.
- **`AddIterationFOMacroTest`** : `run(ctx)` reste sans dataset.
- **`RemoveIterationFOMacroTest` et `FillFieldFOMacroTest`** gardent leurs `Assumptions`. Ce flux ne les utilise
  plus.
- **`MultiviewResponsesSuite`** n'a pas `SkipIsFailureExtension`, et son saut préexistant reste « skipped ». Levé le
  2026-12-16 : la suite porte l'extension et ne saute plus.
- **Le libellé Allure de `MoveQuestionMacroTest`** (« Deplacer la question N vers l'etape 0 ») ne nomme pas le groupe
  d'arrivée.
