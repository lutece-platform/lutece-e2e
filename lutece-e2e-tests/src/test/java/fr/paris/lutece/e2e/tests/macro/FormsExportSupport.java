package fr.paris.lutece.e2e.tests.macro;

import com.microsoft.playwright.Download;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import io.qameta.allure.Step;
import org.junit.jupiter.api.Assertions;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Export asynchrone des reponses Forms par le plugin filegenerator, et lecture du fichier livre.
 *
 * <p>Moteur partage (pas une brique) : {@code ExportResponsesCsv} et {@code ExportResponses} (format PDF) s'y
 * appuient, {@code RefuseExportWithoutFormFilter} y lit les fichiers de l'usager. Chemin reel, releve le 2026-12-07
 * (docs/TESTS-MACRO-FORMS-ITERATIONS-CSV.md) : multivue filtree sur le formulaire, menu {@code #btn_export}, entree
 * {@code button[data-format-export=<code>]} ; le script de la page pose {@code #format_export}, ajoute
 * {@code action_doExportResponses} et poste {@code form#searchForm}. Le serveur repond « Votre demande est en cours de
 * traitement… » <b>meme quand il ne genere rien</b> (format inconnu : {@code MultiviewFormsJspBean.doExportResponses}
 * ajoute ce message hors de la branche de generation) : ce message n'est donc jamais une preuve.</p>
 *
 * <p>La preuve est le fichier : nouvelle ligne {@code li.file-item} de « Mes demandes de fichiers »
 * ({@code jsp/admin/plugins/filegenerator/ManageMyFiles.jsp}), identifiee par difference des {@code file_id} des liens
 * de suppression ({@code view=confirmDeleteFile}, §4-bis.3), etat « Génération terminée », description du format,
 * puis telechargement par le lien de la ligne qui n'est pas celui de suppression (url du file store, jeton compris).
 * Droit d'environnement : {@code VIEW_TEMP_FILES}, donne a l'admin par le seed du banc ({@code seed-forms.sql}).</p>
 */
public final class FormsExportSupport {

    /** Ecran « Mes demandes de fichiers » du plugin filegenerator. */
    public static final String MY_FILES = "/jsp/admin/plugins/filegenerator/ManageMyFiles.jsp";

    /** Lien de suppression d'un fichier, qui porte son id (vue de confirmation depuis filegenerator LUT-35063). */
    static final String FILE_LINK = "a[href*='confirmDeleteFile'][href*='file_id=']";

    /** Etat d'un fichier dont la generation est achevee. */
    public static final String GENERATION_DONE = "Génération terminée";

    /** Message affiche par la multivue apres une demande d'export (affiche aussi quand rien n'est genere). */
    public static final String ASYNC_MESSAGE =
        "Votre demande est en cours de traitement. Le fichier sera disponible dans 'Mes demandes de fichiers' dans quelques minutes.";

    /** Titre du bouton d'export quand aucun formulaire n'est filtre ({@code forms.export.error.filter}). */
    public static final String NO_FORM_FILTER_MESSAGE = "Veuillez sélectionner un formulaire avant de réaliser une demande d'export";

    private static final int POLL_MS = 1_000;

    private FormsExportSupport() {}

    /**
     * Fichier livre par un export.
     *
     * @param fileId      id filegenerator du fichier
     * @param fileName    nom du fichier, relu sur sa ligne et egal au nom propose au telechargement
     * @param content     octets telecharges
     * @param responseIds reponses listees par la multivue filtree au moment de la demande
     */
    public record ExportedFile(int fileId, String fileName, byte[] content, Set<Integer> responseIds) {}

    /**
     * Ids des fichiers de l'usager, lus sur « Mes demandes de fichiers ». Marqueur d'ecran asserte d'abord (champ de
     * filtre {@code #search_files}) : une page d'erreur ou de connexion ne passe pas pour une liste vide.
     */
    public static Set<Integer> fileIds(FormsContext ctx) {
        MacroSupport.navigate(ctx, MY_FILES);
        MacroSupport.exigerPresent(ctx.page.locator("#search_files"),
            "L'ecran « Mes demandes de fichiers » doit etre affiche (url " + ctx.page.url() + ")");
        @SuppressWarnings("unchecked")
        List<String> hrefs = (List<String>) ctx.page.locator(FILE_LINK).evaluateAll("els => els.map(e => e.getAttribute('href'))");
        Set<Integer> ids = new LinkedHashSet<>();
        for (String href : hrefs) {
            Integer id = FormsNonRegSupport.intParam(href, "file_id");
            Assertions.assertNotNull(id, "Lien de suppression de fichier sans file_id : " + href);
            ids.add(id);
        }
        return ids;
    }

    /**
     * Demande l'export des reponses du formulaire courant au format {@code formatCode}, attend le fichier et le
     * telecharge.
     *
     * @param ctx                 contexte (formulaire courant)
     * @param formatCode          code du format, attribut {@code data-format-export} de l'entree du menu
     * @param expectedDescription description attendue sur la ligne du fichier (« Export des réponses au format CSV »)
     * @param timeoutSeconds      delai maximal de generation
     * @return le fichier livre
     */
    public static ExportedFile export(FormsContext ctx, String formatCode, String expectedDescription, int timeoutSeconds) {
        Assertions.assertTrue(ctx.formId > 0, "Un formulaire doit exister (ctx.formId)");
        Page page = ctx.page;
        Set<Integer> before = fileIds(ctx);

        // La multivue filtree sur le formulaire : c'est ce filtre de session que l'export reprend.
        Set<Integer> listed = FormsNonRegSupport.multiviewResponseIds(ctx);
        Assertions.assertFalse(listed.isEmpty(), "La multivue du formulaire " + ctx.formId
            + " doit lister au moins une reponse a exporter (indexation faite ?)");
        Locator menu = page.locator("#btn_export");
        MacroSupport.exigerVisible(menu, "La multivue doit proposer le menu « Exporter » (#btn_export)");
        Assertions.assertTrue(menu.isEnabled(), "Le menu « Exporter » doit etre actif sur la multivue filtree ; titre : "
            + menu.getAttribute("title"));
        menu.click();
        Locator entry = page.locator("#btn_export-content button[data-format-export='" + formatCode + "']");
        MacroSupport.exigerVisible(entry, "Le menu « Exporter » doit proposer le format " + formatCode + " ; entrees : "
            + page.locator("#btn_export-content [data-format-export]").evaluateAll("els => els.map(e => e.getAttribute('data-format-export'))"));
        entry.click();
        page.waitForLoadState();
        Locator accepted = page.locator(".alert-success .alert-heading");
        MacroSupport.exigerVisible(accepted, "La demande d'export doit etre acceptee par la multivue (alertes : "
            + page.locator(".alert:visible").allInnerTexts() + ")");
        Assertions.assertEquals(ASYNC_MESSAGE, accepted.innerText().replaceAll("\\s+", " ").trim(), "Message d'acceptation de l'export");

        // Attente active justifiee : la generation est faite par un thread du plugin
        // filegenerator, sans evenement observable par le navigateur ; « Mes demandes de fichiers » ne se rafraichit pas
        // seule. Seul l'etat relu de la ligne fait foi : on recharge l'ecran chaque seconde jusqu'a « Génération
        // terminée » avec lien de telechargement, ou jusqu'au delai du dataset, puis on asserte l'etat relu (un delai
        // depasse echoue en le disant, jamais en sautant).
        long deadline = System.currentTimeMillis() + timeoutSeconds * 1000L;
        int fileId = -1;
        Map<String, String> row = Map.of();
        while (true) {
            Set<Integer> now = fileIds(ctx);
            now.removeAll(before);
            Assertions.assertTrue(now.size() <= 1, "Un seul fichier nouveau attendu dans « Mes demandes de fichiers » : " + now);
            if (now.size() == 1) {
                if (fileId < 0) {
                    fileId = now.iterator().next();
                    // Enregistre des qu'il apparait : un echec plus loin laisse le fichier connu du nettoyage.
                    ctx.exportFileIds.add(fileId);
                }
                row = fileRow(ctx, fileId);
                if (GENERATION_DONE.equals(row.get("state")) && !row.get("download").isEmpty()) {
                    break;
                }
            }
            if (System.currentTimeMillis() >= deadline) {
                break;
            }
            page.waitForTimeout(POLL_MS);
        }
        Assertions.assertTrue(fileId > 0, "Un fichier nouveau doit apparaitre dans « Mes demandes de fichiers » sous "
            + timeoutSeconds + " s (fichiers avant : " + before + ")");
        Evidence.capture(page, "Fichier d'export " + fileId + " dans « Mes demandes de fichiers »");
        Evidence.texte("Ligne du fichier d'export " + fileId, row.toString());
        Assertions.assertEquals(GENERATION_DONE, row.get("state"), "Etat du fichier d'export " + fileId + " apres " + timeoutSeconds + " s");
        Assertions.assertEquals(expectedDescription, row.get("description"), "Description du fichier d'export " + fileId);
        Assertions.assertFalse(row.get("download").isEmpty(), "Le fichier d'export " + fileId + " doit proposer son telechargement");

        Locator link = page.locator("a[href='" + row.get("download").replace("'", "\\'") + "']").first();
        Download download = page.waitForDownload(link::click);
        Assertions.assertEquals(row.get("name"), download.suggestedFilename(), "Nom du fichier telecharge = nom affiche sur sa ligne");
        try {
            byte[] content = Files.readAllBytes(download.path());
            Assertions.assertTrue(content.length > 0, "Le fichier d'export " + fileId + " ne doit pas etre vide");
            return new ExportedFile(fileId, row.get("name"), content, listed);
        } catch (IOException e) {
            Assertions.fail("Fichier d'export " + fileId + " illisible : " + e.getMessage());
            return null;
        }
    }

    /**
     * Ligne du fichier {@code fileId} sur « Mes demandes de fichiers » (page deja ouverte) : etat ({@code [title=Etat]}),
     * nom ({@code [title^='Nom du fichier']}), description (dernier {@code span[title]} de la colonne du nom), lien de
     * telechargement (lien de la ligne qui n'est pas celui de suppression ; vide tant que la generation n'est pas
     * achevee). La ligne est l'ancetre {@code li} le plus proche du lien de suppression qui porte exactement cet id.
     */
    private static Map<String, String> fileRow(FormsContext ctx, int fileId) {
        @SuppressWarnings("unchecked")
        Map<String, String> row = (Map<String, String>) ctx.page.evaluate("([sel, id]) => {"
            + " const n = e => ((e && e.textContent) || '').replace(/\\s+/g, ' ').trim();"
            + " const a = [...document.querySelectorAll(sel)].find(x => new URLSearchParams(x.getAttribute('href').split('?')[1]).get('file_id') === String(id));"
            + " if (!a) { return null; } const li = a.closest('li');"
            + " if (!li) { return null; }"
            + " const name = li.querySelector(\"[title^='Nom du fichier']\");"
            + " const desc = name ? [...name.parentElement.querySelectorAll('span[title]')].filter(s => s !== name).pop() : null;"
            + " const dl = [...li.querySelectorAll('a[href]')].find(x => !x.getAttribute('href').includes('confirmDeleteFile'));"
            + " return { state: n(li.querySelector(\"[title='Etat']\")), name: n(name), description: n(desc),"
            + "          download: dl ? dl.getAttribute('href') : '' }; }", List.of(FILE_LINK, fileId));
        Assertions.assertNotNull(row, "Ligne du fichier " + fileId + " introuvable dans « Mes demandes de fichiers »");
        return new LinkedHashMap<>(row);
    }

    /**
     * Contenu CSV du fichier livre : le fichier lui-meme ({@code .csv}), ou l'unique entree {@code .csv} de l'archive
     * ({@code .zip}, propriete {@code forms.export.csv.zip=true} du banc). Le nom de l'entree reprend celui de l'archive.
     */
    public static byte[] csvBytes(ExportedFile file) {
        if (file.fileName().endsWith(".csv")) {
            return file.content();
        }
        Assertions.assertTrue(file.fileName().endsWith(".zip"), "Export CSV attendu en .csv ou .zip ; recu : " + file.fileName());
        Map<String, byte[]> entries = unzip(file);
        Assertions.assertEquals(1, entries.size(), "L'archive " + file.fileName() + " doit contenir un seul fichier : " + entries.keySet());
        String entry = entries.keySet().iterator().next();
        String expected = file.fileName().substring(0, file.fileName().length() - ".zip".length()) + ".csv";
        Assertions.assertEquals(expected, entry, "Nom du CSV contenu dans l'archive " + file.fileName());
        return entries.get(entry);
    }

    /** Entrees de l'archive livree (nom -> octets), dans l'ordre de l'archive ; echec si ce n'est pas un zip. */
    public static Map<String, byte[]> unzip(ExportedFile file) {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(file.content()))) {
            for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                if (!entry.isDirectory()) {
                    entries.put(entry.getName(), zip.readAllBytes());
                }
            }
        } catch (IOException e) {
            Assertions.fail("Archive d'export " + file.fileName() + " illisible : " + e.getMessage());
        }
        Assertions.assertFalse(entries.isEmpty(), "L'archive " + file.fileName() + " ne doit pas etre vide");
        return entries;
    }

    /** Ecrit le fichier sous {@code target/forms-export/} et rend son chemin. */
    public static Path save(String name, byte[] content) {
        try {
            Path path = Path.of("target", "forms-export", name);
            Files.createDirectories(path.getParent());
            Files.write(path, content);
            return path;
        } catch (IOException e) {
            Assertions.fail("Ecriture de " + name + " impossible : " + e.getMessage());
            return null;
        }
    }

    /** Marque d'ordre d'octets UTF-8 ({@code EF BB BF}) placee en tete du CSV par {@code CSVFileGenerator}. */
    private static final byte[] UTF8_BOM = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};

    /** Vrai si les octets commencent par la marque d'ordre d'octets UTF-8. */
    public static boolean hasUtf8Bom(byte[] content) {
        return content.length >= 3 && content[0] == UTF8_BOM[0] && content[1] == UTF8_BOM[1] && content[2] == UTF8_BOM[2];
    }

    /**
     * Texte UTF-8 strict du CSV, marque d'ordre d'octets retiree : une sequence invalide (fichier en ISO-8859-1, par
     * exemple) fait echouer au lieu d'etre remplacee en silence.
     */
    public static String utf8Text(byte[] content) {
        int start = hasUtf8Bom(content) ? 3 : 0;
        try {
            return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(content, start, content.length - start)).toString();
        } catch (CharacterCodingException e) {
            Assertions.fail("Le CSV exporte doit etre en UTF-8 valide : " + e.getMessage());
            return null;
        }
    }

    /**
     * Lignes du CSV exporte, chacune decoupee en cellules. Format releve le 2026-12-07 et exige ici, ligne par ligne :
     * fin de ligne LF (pas de CR), chaque cellule entre guillemets (guillemet interne double), chaque cellule suivie de
     * {@code ;} (y compris la derniere). Une ligne qui s'en ecarte fait echouer avec son numero.
     */
    public static List<List<String>> parseStrictCsv(String text) {
        Assertions.assertFalse(text.contains("\r"), "Le CSV exporte doit utiliser des fins de ligne LF seules");
        List<List<String>> rows = new ArrayList<>();
        String[] lines = text.split("\n", -1);
        for (int i = 0; i < lines.length; i++) {
            if (i == lines.length - 1 && lines[i].isEmpty()) {
                break;
            }
            rows.add(parseStrictLine(lines[i], i + 1));
        }
        return rows;
    }

    private static List<String> parseStrictLine(String line, int number) {
        List<String> cells = new ArrayList<>();
        int i = 0;
        while (i < line.length()) {
            Assertions.assertEquals('"', line.charAt(i), "Ligne " + number + " du CSV, colonne " + (cells.size() + 1)
                + " : cellule non entouree de guillemets : " + line);
            StringBuilder cell = new StringBuilder();
            i++;
            while (true) {
                Assertions.assertTrue(i < line.length(), "Ligne " + number + " du CSV : guillemet non referme : " + line);
                char c = line.charAt(i);
                if (c == '"' && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    cell.append('"');
                    i += 2;
                } else if (c == '"') {
                    i++;
                    break;
                } else {
                    cell.append(c);
                    i++;
                }
            }
            Assertions.assertTrue(i < line.length() && line.charAt(i) == ';', "Ligne " + number + " du CSV, colonne " + (cells.size() + 1)
                + " : la cellule doit etre suivie de ';' : " + line);
            i++;
            cells.add(cell.toString());
        }
        Assertions.assertFalse(cells.isEmpty(), "Ligne " + number + " du CSV vide");
        return cells;
    }

    /**
     * Nettoyage best-effort des fichiers d'export du contexte : lien de suppression de la ligne ({@code view=confirmDeleteFile},
     * suivi tel que la page le porte), puis bouton OK de l'AdminMessage de confirmation, seulement si son formulaire
     * poste vers {@code DoDeleteTemporaryFile.jsp} avec le {@code file_id} vise (releve le 2026-12-07 :
     * {@code jsp/admin/plugins/filegenerator/DoDeleteTemporaryFile.jsp?file_id=17&token=...}). Un fichier n'est retire de
     * {@code ctx.exportFileIds} que s'il a disparu de la liste. Appele par {@code FormsNonRegSupport.cleanup}. N'ecrase
     * jamais l'echec du test.
     */
    @Step("Nettoyage : supprimer les fichiers d'export")
    public static void deleteExportFiles(FormsContext ctx) {
        for (int fileId : new ArrayList<>(ctx.exportFileIds)) {
            try {
                FormsNonRegSupport.ensureAdminSession(ctx);
                fileIds(ctx);
                String href = FormsNonRegSupport.linkHref(ctx, "confirmDeleteFile", "file_id", fileId);
                if (href != null) {
                    FormsNonRegSupport.follow(ctx, href);
                    // Ne valider que la confirmation de suppression de CE fichier (AdminMessage, formulaire
                    // DoDeleteTemporaryFile.jsp?file_id=<id>&token=...) : jamais un autre formulaire de la page.
                    Locator form = ctx.page.locator("form[action*='DoDeleteTemporaryFile.jsp']");
                    if (form.count() == 1
                        && Integer.valueOf(fileId).equals(FormsNonRegSupport.intParam(form.getAttribute("action"), "file_id"))) {
                        form.locator("button[type='submit']").click();
                        ctx.page.waitForLoadState();
                    }
                }
                if (!fileIds(ctx).contains(fileId)) {
                    ctx.exportFileIds.remove(Integer.valueOf(fileId));
                }
            } catch (Throwable ignored) {
                // best-effort : le fichier reste 30 jours dans « Mes demandes de fichiers »
            }
        }
    }
}
