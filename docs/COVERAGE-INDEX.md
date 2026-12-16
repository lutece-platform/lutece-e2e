# Index de couverture des tests macro

`lutece-e2e-tests/scripts/coverage-index.py` répond à la question : **quels tests rejouer quand tel écran d'un
plugin change ?** Il lit les sources Java (`lutece-e2e-core`, `lutece-e2e-tests`) sans les compiler, en moins
d'une seconde, et n'a besoin que de Python 3 (bibliothèque standard).

```bash
# Écrit lutece-e2e-tests/target/coverage-index.json (généré, jamais commité)
python3 lutece-e2e-tests/scripts/coverage-index.py

# Ce que l'index rattache, et ce qu'il ne sait pas rattacher
python3 lutece-e2e-tests/scripts/coverage-index.py --stats

# Tests exécutables (Classe#méthode) qui traversent ces écrans ; <plugin>:* = tout écran du plugin
python3 lutece-e2e-tests/scripts/coverage-index.py --match forms:view=modifyConditionControl forms:ManageControls.jsp
```

## Les clés d'écran

| Clé | Lue dans |
|---|---|
| `forms:ManageControls.jsp` | une URL ou un sélecteur contenant la JSP ; plugin pris dans `jsp/admin/plugins/<plugin>/` |
| `forms:view=modifyConditionControl` | `view=<vue>` dans une URL, ou un bouton `name="view_<vue>"` |
| `forms:action=modifyControl` | `action=<action>` dans une URL, ou un bouton `name="action_<action>"` |
| `forms:page=forms` | `Portal.jsp?page=<xpage>` (front-office) |
| `core:AdminLogin.jsp` | une JSP du core (`jsp/admin/` hors plugins) |

Ce sont les éléments que l'inventaire d'un plugin (`@View`, `@Action`, JSP, XPage) permet de déduire d'un diff :
le côté composant n'a qu'à produire les mêmes clés pour retrouver les tests.

## Ce que contient l'index

- `classes` : pour chaque brique, scénario, suite et classe de support, les écrans qu'elle **pilote**. Pour une
  brique, c'est son `run()` et ses aides, pas son `@Test` autonome, qui prépare un formulaire avant d'appeler
  `run()`.
- `tests` : pour chaque test exécutable (`Classe#méthode`, avec son nom qualifié pour `-Dtest=`), tout ce qu'il
  traverse — préparation, briques appelées, `@BeforeEach` de sa hiérarchie — et la liste des briques jouées.
  `cleanup_screens` liste à part les écrans traversés seulement par le nettoyage (`cleanup*`, `*Cleanup`) : un test
  qui supprime des catégories en fin de course ne pilote pas l'écran des catégories.
  `ordered` signale une classe `@TestMethodOrder`, dont chaque test dépend des précédents : elle se joue en entier.
  `suites` liste les suites `@Suite @SelectClasses` qui enchaînent une telle classe avec d'autres
  (`FormsCreationTest` utilise le workflow de `WorkflowCreationTest`) : elle ne se joue que par l'une d'elles.
- `screens` : pour chaque clé, les briques qui la pilotent et les tests qui la traversent.

L'analyse suit les chaînes littérales, les constantes `String` (même définies dans une autre classe), les
concaténations, les appels `Classe.méthode(...)`, les appels internes et hérités, `new Classe(...)` et les appels
sur une variable typée par une classe du dépôt (Page Objects).

## Limites

- Une URL construite à l'exécution (lue dans un lien de la page) n'est pas vue. Deux rattachements sont donc
  déduits plutôt que lus, et listés dans `implicit` : une brique front-office qui agit sur la page déjà ouverte est
  rattachée à l'XPage de son plugin ; une brique nommée d'après une action (`DuplicateQuestionMacroTest`) porte
  `action=duplicateQuestion` et `action=doDuplicateQuestion`, car elle déclenche souvent l'action par un bouton
  sans nom. Ces clés déduites peuvent nommer une action qui n'existe pas : elles ne servent qu'à être retrouvées.
- `--stats` liste ce qui reste sans écran : sur `develop` 51c9c34, 2 tests sur 210
  (`RbacConfigurationTest#testAddResourceControls`, `#testConfigureFeatureGroups`).
- Un écran qu'aucun test ne traverse donne une liste vide : c'est un trou de couverture, pas la preuve qu'un
  changement de cet écran est sans risque.
