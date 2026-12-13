package app.worldtv;

import java.text.Collator;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Menu language. Strings are written in English in the code and looked up here; anything missing
 * falls back to English. Country names come from Android's own locale data, so every country is covered.
 */
final class I18n {
    /** Setting values, and how each language is shown in the picker (in its own language). */
    static final String[] CODES = {"auto", "en", "es", "fr", "de", "pt", "it", "zh", "ja", "ko", "hi", "vi", "th", "id"};
    static final String[] NAMES = {"Device language", "English", "Español", "Français", "Deutsch", "Português", "Italiano",
            "中文（简体）", "日本語", "한국어", "हिन्दी", "Tiếng Việt", "ไทย", "Bahasa Indonesia"};

    /** Translation columns: the European languages here, the Asian ones in {@link I18nAsia}. */
    private static final String[] COLUMNS = {"es", "fr", "de", "pt", "it", "zh", "ja", "ko", "hi", "vi", "th", "id"};
    private static final Map<String, String[]> T = new HashMap<>();
    private static int col = -1; // -1 = English
    private static Locale locale = Locale.ENGLISH;
    private static Collator collator = Collator.getInstance(Locale.ENGLISH);

    static synchronized void set(String code) {
        String lang = code == null || code.equals("auto") ? Locale.getDefault().getLanguage() : code;
        if (lang.equals("in")) lang = "id"; // Android still reports Indonesian by its old code
        col = -1;
        for (int i = 0; i < COLUMNS.length; i++) if (COLUMNS[i].equals(lang)) col = i;
        locale = col < 0 ? Locale.ENGLISH : lang.equals("zh") ? Locale.SIMPLIFIED_CHINESE : new Locale(lang);
        collator = Collator.getInstance(locale);
        collator.setStrength(Collator.PRIMARY); // ignore case and accents when sorting
        SORT_KEYS.clear();
    }

    static Locale locale() {
        return locale;
    }

    static String t(String en) {
        if (col < 0) return en;
        String[] tr = T.get(en);
        return tr != null && tr[col] != null ? tr[col] : en;
    }

    /** Translates a template, then fills in its %s / %d. Numbers are kept plain (no 1.674 vs 1,674). */
    static String f(String en, Object... args) {
        return String.format(Locale.ROOT, t(en), args);
    }

    static String upper(String en) {
        return t(en).toUpperCase(locale);
    }

    /** "1 channel" / "12 channels", "1 station" / "12 stations". */
    static String count(int n, boolean radio) {
        if (n == 1) return t(radio ? "1 station" : "1 channel");
        return f(radio ? "%d stations" : "%d channels", n);
    }

    /** A country's name in the menu language, or the fallback when Android doesn't know the code. */
    static String country(String code, String fallback) {
        if (col < 0 || code == null || code.length() != 2) return fallback;
        String c = code.equalsIgnoreCase("UK") ? "GB" : code.toUpperCase(Locale.ROOT);
        String n = new Locale("", c).getDisplayCountry(locale);
        return n.isEmpty() || n.equalsIgnoreCase(c) ? fallback : n;
    }

    /** The English country name, so English searches keep working in any language. */
    static String countryEnglish(String code) {
        if (code == null || code.length() != 2) return "";
        String c = code.equalsIgnoreCase("UK") ? "GB" : code.toUpperCase(Locale.ROOT);
        String n = new Locale("", c).getDisplayCountry(Locale.ENGLISH);
        return n.equalsIgnoreCase(c) ? "" : n;
    }

    /** Well-known former or informal names, so searching "turkey" finds Türkiye, "holland" the Netherlands, etc. */
    private static final Map<String, String> ISO3 = new HashMap<>();
    private static final Map<String, String> ALIASES = new HashMap<>();

    static {
        for (String code : Locale.getISOCountries()) {
            try {
                ISO3.put(code, new Locale("", code).getISO3Country().toLowerCase(Locale.ROOT));
            } catch (java.util.MissingResourceException ignored) {
                // Some older TVs ship partial locale tables.
            }
        }
        ALIASES.put("TR", "turkey turkiye");
        ALIASES.put("CZ", "czech republic czechia");
        ALIASES.put("SZ", "swaziland");
        ALIASES.put("CI", "ivory coast cote d'ivoire");
        ALIASES.put("MK", "macedonia");
        ALIASES.put("MM", "burma");
        ALIASES.put("CV", "cape verde");
        ALIASES.put("TL", "east timor");
        ALIASES.put("NL", "holland");
        ALIASES.put("GB", "uk britain great britain england scotland wales northern ireland");

        ALIASES.put("US", "usa america united states of america the states estados unidos eeuu");
        ALIASES.put("DE", "deutschland alemania allemagne");
        ALIASES.put("ES", "espana");
        ALIASES.put("BR", "brasil");
        ALIASES.put("IT", "italia");
        ALIASES.put("JP", "nihon nippon");
        ALIASES.put("IN", "bharat");
        ALIASES.put("CN", "prc people's republic of china");
        ALIASES.put("CH", "schweiz suisse svizzera");
        ALIASES.put("NZ", "aotearoa");
        ALIASES.put("GR", "hellas ellada");
        ALIASES.put("SA", "ksa");
        ALIASES.put("PH", "pilipinas");
        ALIASES.put("IE", "eire");
        ALIASES.put("AT", "osterreich");
        ALIASES.put("TH", "siam");
        ALIASES.put("LK", "ceylon");
        ALIASES.put("KH", "kampuchea");
        ALIASES.put("KR", "korea south korea");
        ALIASES.put("KP", "north korea");
        ALIASES.put("RU", "russia russian federation");
        ALIASES.put("VA", "vatican holy see");
        ALIASES.put("CD", "congo kinshasa drc");
        ALIASES.put("CG", "congo brazzaville");
        ALIASES.put("AE", "uae emirates");
        ALIASES.put("PS", "palestine");
        ALIASES.put("BO", "bolivia");
        ALIASES.put("VE", "venezuela");
        ALIASES.put("IR", "iran persia");
        ALIASES.put("LA", "laos");
        ALIASES.put("SY", "syria");
        ALIASES.put("TW", "taiwan");
        ALIASES.put("VN", "vietnam viet nam");
    }

    /** Query is already accent-folded by Channel.norm. ISO codes match whole queries. */
    static boolean countryMatches(String code, String name, String query) {
        if (query.isEmpty()) return false;
        String iso = code.equalsIgnoreCase("UK") ? "GB" : code.toUpperCase(Locale.ROOT);
        String abbr = query.replace(".", "").trim();
        if (abbr.isEmpty()) return false;
        if (iso.equalsIgnoreCase(abbr) || abbr.equals(ISO3.get(iso))) return true;
        String aliases = ALIASES.get(iso);
        if (aliases != null && aliases.contains(abbr)) return true;
        return Channel.norm(name).contains(query) || Channel.norm(countryEnglish(iso)).contains(query);
    }

    /** Leading symbols ("_DEEJAY", "- DJ", ".977") don't count, so names file under their first letter or digit. */
    private static final java.util.regex.Pattern LEADING_SYMBOLS = java.util.regex.Pattern.compile("^[^\\p{L}\\p{N}]+");
    /** Sort keys stay valid until the menu language changes; channels that are no longer listed drop out. */
    private static final Map<Channel, java.text.CollationKey> SORT_KEYS = new java.util.WeakHashMap<>();

    private static java.text.CollationKey sortKey(Channel c) {
        java.text.CollationKey k = SORT_KEYS.get(c);
        if (k == null) SORT_KEYS.put(c, k = collator.getCollationKey(LEADING_SYMBOLS.matcher(c.name).replaceFirst("")));
        return k;
    }

    /** Sorts channels by name in the menu language, using cached keys (fast for 10,000+ stations). */
    static synchronized void sortByName(java.util.List<Channel> list) {
        java.util.List<Object[]> keyed = new java.util.ArrayList<>(list.size());
        for (Channel c : list) keyed.add(new Object[]{sortKey(c), c});
        java.util.Collections.sort(keyed, (x, y) -> ((java.text.CollationKey) x[0]).compareTo((java.text.CollationKey) y[0]));
        for (int i = 0; i < list.size(); i++) list.set(i, (Channel) keyed.get(i)[1]);
    }

    /** The same order as {@link #sortByName}, one pair at a time (merging a new page into a sorted list). */
    static synchronized int compareNames(Channel a, Channel b) {
        return sortKey(a).compareTo(sortKey(b));
    }

    static synchronized int compare(String a, String b) {
        return collator.compare(a, b);
    }

    private static String[] row(String en) {
        String[] r = T.get(en);
        if (r == null) T.put(en, r = new String[COLUMNS.length]);
        return r;
    }

    /** Spanish, French, German, Portuguese, Italian. */
    private static void m(String en, String es, String fr, String de, String pt, String it) {
        String[] r = row(en);
        r[0] = es;
        r[1] = fr;
        r[2] = de;
        r[3] = pt;
        r[4] = it;
    }

    /** Chinese (Simplified), Japanese, Korean, Hindi, Vietnamese, Thai, Indonesian. */
    static void a(String en, String zh, String ja, String ko, String hi, String vi, String th, String id) {
        String[] r = row(en);
        r[5] = zh;
        r[6] = ja;
        r[7] = ko;
        r[8] = hi;
        r[9] = vi;
        r[10] = th;
        r[11] = id;
    }

    static {
        // ---- Menu and guide
        m("Radio", "Radio", "Radio", "Radio", "Rádio", "Radio");
        m("Favorites", "Favoritos", "Favoris", "Favoriten", "Favoritos", "Preferiti");
        m("Recent", "Recientes", "Récents", "Zuletzt gesehen", "Recentes", "Recenti");
        m("Nothing here yet.\nChannels you watch show up here.", "Aún no hay nada.\nAquí aparecerán los canales que veas.", "Rien pour l'instant.\nLes chaînes que vous regardez apparaîtront ici.", "Noch nichts hier.\nHier erscheinen Sender, die du ansiehst.", "Nada aqui ainda.\nOs canais que você assistir aparecem aqui.", "Ancora niente.\nQui compariranno i canali che guardi.");
        m("Nothing here yet.\nStations you listen to show up here.", "Aún no hay nada.\nAquí aparecerán las emisoras que escuches.", "Rien pour l'instant.\nLes stations que vous écoutez apparaîtront ici.", "Noch nichts hier.\nHier erscheinen Sender, die du hörst.", "Nada aqui ainda.\nAs estações que você ouvir aparecem aqui.", "Ancora niente.\nQui compariranno le stazioni che ascolti.");
        m("Recently played", "Reproducidos recientemente", "Lus récemment", "Zuletzt gespielt", "Tocados recentemente", "Riprodotti di recente");
        m("How many to remember, for TV and for radio", "Cuántos recordar, para TV y para radio", "Combien en garder, pour la TV et pour la radio", "Wie viele gemerkt werden, je für TV und Radio", "Quantos lembrar, para TV e para rádio", "Quanti ricordarne, per TV e per radio");
        m("Clear recently played", "Borrar reproducidos recientemente", "Effacer l'historique", "Verlauf löschen", "Limpar os recentes", "Cancella i recenti");
        m("Removes %d recently played channels and stations", "Quita %d canales y emisoras recientes", "Retire %d chaînes et stations récentes", "Entfernt %d zuletzt gespielte Sender", "Remove %d canais e estações recentes", "Rimuove %d canali e stazioni recenti");
        m("Nothing played yet", "Aún no se ha reproducido nada", "Rien n'a encore été lu", "Noch nichts abgespielt", "Nada tocado ainda", "Ancora niente riprodotto");
        m("Clear recent searches", "Borrar búsquedas recientes", "Effacer les recherches récentes", "Letzte Suchen löschen", "Limpar pesquisas recentes", "Cancella le ricerche recenti");
        m("Removes %d recent TV and radio searches", "Quita %d búsquedas recientes de TV y radio", "Retire %d recherches récentes TV et radio", "Entfernt %d letzte TV- und Radiosuchen", "Remove %d pesquisas recentes de TV e rádio", "Rimuove %d ricerche recenti di TV e radio");
        m("No recent searches", "No hay búsquedas recientes", "Aucune recherche récente", "Keine letzten Suchen", "Nenhuma pesquisa recente", "Nessuna ricerca recente");
        m("Recent searches cleared", "Búsquedas recientes borradas", "Recherches récentes effacées", "Letzte Suchen gelöscht", "Pesquisas recentes limpas", "Ricerche recenti cancellate");
        m("Recently played cleared", "Recientes borrados", "Historique effacé", "Verlauf gelöscht", "Recentes limpos", "Recenti cancellati");
        m("Search", "Buscar", "Rechercher", "Suche", "Pesquisar", "Cerca");
        m("Globe", "Globo", "Globe", "Globus", "Globo", "Globo");
        m("Random channel", "Canal al azar", "Chaîne au hasard", "Zufälliger Sender", "Canal aleatório", "Canale a caso");
        m("Random station", "Emisora al azar", "Station au hasard", "Zufälliger Sender", "Estação aleatória", "Stazione a caso");
        m("Popular worldwide", "Populares en el mundo", "Populaires dans le monde", "Weltweit beliebt", "Populares no mundo", "Popolari nel mondo");
        m("Settings", "Ajustes", "Paramètres", "Einstellungen", "Configurações", "Impostazioni");
        m("Refresh channel list", "Actualizar la lista de canales", "Actualiser la liste des chaînes", "Senderliste aktualisieren", "Atualizar a lista de canais", "Aggiorna l'elenco dei canali");
        m("Refresh stations", "Actualizar emisoras", "Actualiser les stations", "Sender aktualisieren", "Atualizar estações", "Aggiorna le stazioni");
        m("TV channels by country", "Canales de TV por país", "Chaînes TV par pays", "TV-Sender nach Land", "Canais de TV por país", "Canali TV per paese");
        m("TV channels by category", "Canales de TV por categoría", "Chaînes TV par catégorie", "TV-Sender nach Kategorie", "Canais de TV por categoria", "Canali TV per categoria");
        m("Radio stations by country", "Emisoras de radio por país", "Stations de radio par pays", "Radiosender nach Land", "Estações de rádio por país", "Stazioni radio per paese");
        m("Other / unsorted", "Otros / sin clasificar", "Autres / non classés", "Sonstige / unsortiert", "Outros / sem classificação", "Altro / non classificati");
        m("Type a name…", "Escribe un nombre…", "Tapez un nom…", "Namen eingeben…", "Digite um nome…", "Scrivi un nome…");
        m("Nothing playing", "No se reproduce nada", "Rien en lecture", "Es läuft nichts", "Nada tocando", "Niente in riproduzione");
        m("Pick a channel", "Elige un canal", "Choisissez une chaîne", "Wähle einen Sender", "Escolha um canal", "Scegli un canale");
        m("OK  ·  play, then full screen", "OK  ·  reproducir, luego pantalla completa", "OK  ·  lire, puis plein écran", "OK  ·  abspielen, dann Vollbild", "OK  ·  tocar, depois tela cheia", "OK  ·  riproduci, poi schermo intero");
        m("Hold ↑  ·  jump to the TV / Radio switch", "Mantén ↑  ·  ir al selector TV / Radio", "↑ maintenu  ·  aller au choix TV / Radio", "↑ halten  ·  zum TV-/Radio-Schalter", "Segure ↑  ·  ir ao seletor TV / Rádio", "Tieni premuto ↑  ·  vai al selettore TV / Radio");
        m("Hold OK  ·  add / remove favorite", "Mantén OK  ·  añadir / quitar favorito", "OK maintenu  ·  ajouter / retirer des favoris", "OK halten  ·  Favorit hinzufügen / entfernen", "Segure OK  ·  adicionar / remover favorito", "Tieni premuto OK  ·  aggiungi / togli preferito");
        m("→  ·  full screen", "→  ·  pantalla completa", "→  ·  plein écran", "→  ·  Vollbild", "→  ·  tela cheia", "→  ·  schermo intero");
        m("←  menu", "←  menú", "←  menu", "←  Menü", "←  menu", "←  menu");
        m("Last 14 days", "Últimos 14 días", "14 derniers jours", "Letzte 14 Tage", "Últimos 14 dias", "Ultimi 14 giorni");
        m("Habits", "Hábitos", "Habitudes", "Gewohnheiten", "Hábitos", "Abitudini");
        m("Current streak", "Racha actual", "Série en cours", "Aktuelle Serie", "Sequência atual", "Serie attuale");
        m("Longest streak", "Racha más larga", "Plus longue série", "Längste Serie", "Maior sequência", "Serie più lunga");
        m("Daily average", "Promedio diario", "Moyenne par jour", "Tagesdurchschnitt", "Média diária", "Media giornaliera");
        m("on days you tune in", "en los días que sintonizas", "les jours où vous regardez ou écoutez", "an Tagen, an denen du einschaltest", "nos dias em que você sintoniza", "nei giorni in cui ti sintonizzi");
        m("%d days", "%d días", "%d jours", "%d Tage", "%d dias", "%d giorni");
        m("1 day", "1 día", "1 jour", "1 Tag", "1 dia", "1 giorno");
        m("TV and radio", "TV y radio", "TV et radio", "TV und Radio", "TV e rádio", "TV e radio");
        m("TV", "TV", "TV", "TV", "TV", "TV");
        m("Countries explored", "Países explorados", "Pays explorés", "Entdeckte Länder", "Países explorados", "Paesi esplorati");
        m("OK to see them on the globe", "OK para verlos en el globo", "OK pour les voir sur le globe", "OK, um sie auf dem Globus zu sehen", "OK para vê-los no globo", "OK per vederli sul globo");
        m("Your %d in WorldTV", "Tu %d en WorldTV", "Votre %d sur WorldTV", "Dein %d mit WorldTV", "Seu %d no WorldTV", "Il tuo %d su WorldTV");
        m("Time, busiest month, favorites and more", "Tiempo, mes más activo, favoritos y más", "Temps, mois le plus actif, favoris et plus", "Zeit, aktivster Monat, Favoriten und mehr", "Tempo, mês mais ativo, favoritos e mais", "Tempo, mese più attivo, preferiti e altro");
        m("Time tuned in", "Tiempo sintonizado", "Temps passé", "Eingeschaltete Zeit", "Tempo sintonizado", "Tempo di visione e ascolto");
        m("Days you tuned in", "Días que sintonizaste", "Jours d'écoute", "Tage mit WorldTV", "Dias em que você sintonizou", "Giorni di visione e ascolto");
        m("Month by month", "Mes a mes", "Mois par mois", "Monat für Monat", "Mês a mês", "Mese per mese");
        m("Busiest month", "Mes más activo", "Mois le plus actif", "Aktivster Monat", "Mês mais ativo", "Mese più attivo");
        m("Busiest day", "Día más activo", "Jour le plus actif", "Aktivster Tag", "Dia mais ativo", "Giorno più attivo");
        m("Streams that failed most", "Transmisiones que más fallaron", "Flux qui ont le plus échoué", "Am häufigsten ausgefallen", "Transmissões que mais falharam", "Flussi che hanno fallito di più");
        m("Failed %d of %d tries", "Falló %d de %d intentos", "Échec %d fois sur %d", "%d von %d Versuchen fehlgeschlagen", "Falhou %d de %d tentativas", "Fallito %d volte su %d");
        m("OK on a channel or station plays it", "OK en un canal o emisora lo reproduce", "OK sur une chaîne ou une station la lance", "OK auf einem Sender startet ihn", "OK num canal ou estação reproduz", "OK su un canale o una stazione lo avvia");
        m("BACK to return to Stats", "ATRÁS para volver a Estadísticas", "RETOUR pour revenir aux statistiques", "ZURÜCK zur Statistik", "VOLTAR para regressar às estatísticas", "INDIETRO per tornare alle statistiche");
        m("Countries you've tuned in to", "Países que has sintonizado", "Pays que vous avez explorés", "Länder, die du entdeckt hast", "Países que você sintonizou", "Paesi che hai esplorato");
        m("Hide streams that failed", "Ocultar transmisiones que fallaron", "Masquer les flux en échec", "Ausgefallene Streams ausblenden", "Ocultar transmissões que falharam", "Nascondi i flussi non funzionanti");
        m("Channels and stations that didn't play the last time; they're tried again after a week", "Canales y emisoras que no funcionaron la última vez; se vuelven a probar al cabo de una semana", "Chaînes et stations qui n'ont pas fonctionné la dernière fois ; elles sont réessayées au bout d'une semaine", "Sender, die beim letzten Mal nicht liefen; sie werden nach einer Woche wieder versucht", "Canais e estações que não funcionaram da última vez; voltam a ser testados após uma semana", "Canali e stazioni che l'ultima volta non hanno funzionato; vengono riprovati dopo una settimana");
        m("That channel isn't working. Trying another…", "Ese canal no funciona. Probando otro…", "Cette chaîne ne fonctionne pas. Essai d'une autre…", "Dieser Sender funktioniert nicht. Ich versuche einen anderen…", "Esse canal não está funcionando. Tentando outro…", "Questo canale non funziona. Ne provo un altro…");
        m("That station isn't working. Trying another…", "Esa emisora no funciona. Probando otra…", "Cette station ne fonctionne pas. Essai d'une autre…", "Dieser Sender funktioniert nicht. Ich versuche einen anderen…", "Essa estação não está funcionando. Tentando outra…", "Questa stazione non funziona. Ne provo un'altra…");
        m("Random picks from", "Elección aleatoria de", "Choix aléatoire parmi", "Zufallsauswahl aus", "Escolha aleatória de", "Scelta casuale da");
        m("Where Random channel and Random station choose from", "De dónde eligen Canal al azar y Emisora al azar", "Où Chaîne au hasard et Station au hasard choisissent", "Woraus Zufälliger Sender wählt", "De onde Canal aleatório e Estação aleatória escolhem", "Da dove scelgono Canale a caso e Stazione a caso");
        m("All countries", "Todos los países", "Tous les pays", "Alle Länder", "Todos os países", "Tutti i paesi");
        m("The country you're on", "El país en el que estás", "Le pays où vous êtes", "Das Land, in dem du gerade bist", "O país em que você está", "Il paese in cui sei");
        m("Any", "Cualquiera", "Toutes", "Alle", "Qualquer", "Qualsiasi");
        m("Random TV category", "Categoría de TV al azar", "Catégorie TV au hasard", "Zufällige TV-Kategorie", "Categoria de TV aleatória", "Categoria TV casuale");
        m("Category for Random channel", "Categoría para Canal al azar", "Catégorie pour Chaîne au hasard", "Kategorie für Zufälliger Sender", "Categoria para Canal aleatório", "Categoria per Canale a caso");
        m("Random radio genre", "Género de radio al azar", "Genre radio au hasard", "Zufälliges Radio-Genre", "Gênero de rádio aleatório", "Genere radio casuale");
        m("Genre for Random station", "Género para Emisora al azar", "Genre pour Station au hasard", "Genre für Zufälliger Sender", "Gênero para Estação aleatória", "Genere per Stazione a caso");
        m("← →  jump by letter", "← →  saltar por letra", "← →  sauter par lettre", "← →  nach Buchstaben springen", "← →  pular por letra", "← →  salta per lettera");
        m("OK  select  ·  BACK  cancel", "OK  elegir  ·  ATRÁS  cancelar", "OK  choisir  ·  RETOUR  annuler", "OK  wählen  ·  ZURÜCK  abbrechen", "OK  escolher  ·  VOLTAR  cancelar", "OK  scegli  ·  INDIETRO  annulla");
        m("No %s channels in %s", "No hay canales de %1$s en %2$s", "Aucune chaîne %1$s (%2$s)", "Keine %1$s-Sender in %2$s", "Nenhum canal de %1$s em %2$s", "Nessun canale %1$s (%2$s)");
        m("No channels in %s", "No hay canales en %s", "Aucune chaîne (%s)", "Keine Sender in %s", "Nenhum canal em %s", "Nessun canale (%s)");
        m("No %s channels found", "No se encontraron canales de %s", "Aucune chaîne %s trouvée", "Keine %s-Sender gefunden", "Nenhum canal de %s encontrado", "Nessun canale %s trovato");
        m("No %s stations in %s", "No hay emisoras de %1$s en %2$s", "Aucune station %1$s (%2$s)", "Keine %1$s-Sender in %2$s", "Nenhuma estação de %1$s em %2$s", "Nessuna stazione %1$s (%2$s)");
        m("No stations in %s", "No hay emisoras en %s", "Aucune station (%s)", "Keine Sender in %s", "Nenhuma estação em %s", "Nessuna stazione (%s)");
        m("No %s stations found", "No se encontraron emisoras de %s", "Aucune station %s trouvée", "Keine %s-Sender gefunden", "Nenhuma estação de %s encontrada", "Nessuna stazione %s trovata");
        m("Broadcast language", "Idioma de emisión", "Langue de diffusion", "Sendesprache", "Idioma de transmissão", "Lingua di trasmissione");
        m("Only show and pick TV channels or radio stations in this language", "Solo muestra y elige canales o emisoras en este idioma", "Affiche et choisit uniquement les chaînes ou stations dans cette langue", "Nur TV- oder Radiosender in dieser Sprache zeigen und wählen", "Mostra e escolhe apenas canais ou estações neste idioma", "Mostra e sceglie solo canali o stazioni in questa lingua");
        m("Skip broken channels while surfing", "Saltar canales caídos al hacer zapping", "Ignorer les chaînes en panne en zappant", "Defekte Sender beim Zappen überspringen", "Pular canais fora do ar ao mudar", "Salta i canali non funzionanti facendo zapping");
        m("When changing channels with ↑ / ↓, automatically try the next one if a stream fails", "Al cambiar de canal con ↑ / ↓, prueba el siguiente si falla la transmisión", "En changeant de chaîne avec ↑ / ↓, passe automatiquement à la suivante si un flux échoue", "Beim Senderwechsel mit ↑ / ↓ automatisch den nächsten versuchen, wenn ein Stream ausfällt", "Ao mudar de canal com ↑ / ↓, tenta o próximo automaticamente se falhar", "Cambiando canale con ↑ / ↓, prova automaticamente il successivo se un flusso fallisce");
        m("That channel isn't working. Skipping to next…", "Ese canal no funciona. Saltando al siguiente…", "Cette chaîne ne fonctionne pas. Passage à la suivante…", "Dieser Sender funktioniert nicht. Springe zum nächsten…", "Esse canal não está funcionando. Pulando para o próximo…", "Questo canale non funziona. Passo al successivo…");
        m("That station isn't working. Skipping to next…", "Esa emisora no funciona. Saltando a la siguiente…", "Cette station ne fonctionne pas. Passage à la suivante…", "Dieser Sender funktioniert nicht. Springe zum nächsten…", "Essa estação não está funcionando. Pulando para a próxima…", "Questa stazione non funziona. Passo alla successiva…");
        m("Sleep timer", "Temporizador de apagado", "Minuterie de veille", "Sleep-Timer", "Temporizador", "Timer di spegnimento");
        m("Automatically stop playback after a set time", "Detiene la reproducción automáticamente pasado un tiempo", "Arrête automatiquement la lecture après un délai défini", "Stoppt die Wiedergabe automatisch nach einer festgelegten Zeit", "Para a reprodução automaticamente após um tempo definido", "Interrompe automaticamente la riproduzione dopo un tempo impostato");
        m("%d min left", "Quedan %d min", "%d min restantes", "Noch %d Min.", "Faltam %d min", "%d min rimasti");
        m("Sleep timer off", "Temporizador desactivado", "Minuterie désactivée", "Sleep-Timer aus", "Temporizador desativado", "Timer disattivato");
        m("Sleep timer: %d min", "Temporizador: %d min", "Minuterie : %d min", "Sleep-Timer: %d Min.", "Temporizador: %d min", "Timer: %d min");
        m("Sleep timer: stopping in 1 minute", "Temporizador: se detendrá en 1 minuto", "Minuterie : arrêt dans 1 minute", "Sleep-Timer: Stopp in 1 Minute", "Temporizador: parando em 1 minuto", "Timer: arresto tra 1 minuto");
        m("Sleep timer ended  ·  press ▶ to resume", "Temporizador terminado  ·  pulsa ▶ para reanudar", "Minuterie terminée  ·  appuyez sur ▶ pour reprendre", "Sleep-Timer abgelaufen  ·  ▶ zum Fortsetzen", "Temporizador encerrado  ·  pressione ▶ para continuar", "Timer terminato  ·  premi ▶ per riprendere");
        m("→  options", "→  opciones", "→  options", "→  Optionen", "→  opções", "→  opzioni");
        m("Options", "Opciones", "Options", "Optionen", "Opções", "Opzioni");
        m("OK  choose  ·  ← or BACK  close", "OK  elegir  ·  ← o ATRÁS  cerrar", "OK  choisir  ·  ← ou RETOUR  fermer", "OK  wählen  ·  ← oder ZURÜCK  schließen", "OK  escolher  ·  ← ou VOLTAR  fechar", "OK  scegli  ·  ← o INDIETRO  chiudi");
        m("Previous channel", "Canal anterior", "Chaîne précédente", "Vorheriger Sender", "Canal anterior", "Canale precedente");
        m("No previous channel yet", "Aún no hay canal anterior", "Aucune chaîne précédente", "Noch kein vorheriger Sender", "Nenhum canal anterior ainda", "Nessun canale precedente");
        m("Switch stream", "Cambiar de emisión", "Changer de flux", "Stream wechseln", "Trocar transmissão", "Cambia flusso");
        m("Audio track", "Pista de audio", "Piste audio", "Tonspur", "Faixa de áudio", "Traccia audio");
        m("Track %d", "Pista %d", "Piste %d", "Spur %d", "Faixa %d", "Traccia %d");
        m("Split screen", "Pantalla dividida", "Écran partagé", "Geteilter Bildschirm", "Tela dividida", "Schermo diviso");
        m("Watch 2 channels side by side", "Ver 2 canales a la vez", "Regarder 2 chaînes côte à côte", "2 Sender nebeneinander ansehen", "Assistir a 2 canais lado a lado", "Guarda 2 canali affiancati");
        m("Watch up to 4 channels at once", "Ver hasta 4 canales a la vez", "Regarder jusqu'à 4 chaînes à la fois", "Bis zu 4 Sender gleichzeitig ansehen", "Assistir a até 4 canais ao mesmo tempo", "Guarda fino a 4 canali contemporaneamente");
        m("◀ ▲ ▼ ▶  pick stream", "◀ ▲ ▼ ▶  elegir pantalla", "◀ ▲ ▼ ▶  choisir un flux", "◀ ▲ ▼ ▶  Stream wählen", "◀ ▲ ▼ ▶  escolher tela", "◀ ▲ ▼ ▶  scegli schermo");
        m("Quad view", "Vista cuádruple", "Vue quadruple", "4-fach-Ansicht", "Tela quádrupla", "Vista quadrupla");
        m("Watch 4 channels at once", "Ver 4 canales a la vez", "Regarder 4 chaînes à la fois", "4 Sender gleichzeitig ansehen", "Assistir a 4 canais ao mesmo tempo", "Guarda 4 canali contemporaneamente");
        m("Layout", "Diseño", "Disposition", "Layout", "Layout", "Disposizione");
        m("Grid", "Cuadrícula", "Grille", "Raster", "Grade", "Griglia");
        m("Focus", "Enfoque", "Focus", "Fokus", "Foco", "Primo piano");
        m("Put in main view", "Ampliar este canal", "Afficher en grand", "Als Hauptbild zeigen", "Exibir em destaque", "Mostra in primo piano");
        m("Add stream", "Añadir canal", "Ajouter un flux", "Stream hinzufügen", "Adicionar canal", "Aggiungi canale");
        m("%d of %d streams", "%d de %d canales", "%d sur %d flux", "%d von %d Streams", "%d de %d canais", "%d di %d canali");
        m("Remove this stream", "Quitar este canal", "Retirer ce flux", "Diesen Stream entfernen", "Remover este canal", "Rimuovi questo canale");
        m("%d streams", "%d canales", "%d flux", "%d Streams", "%d canais", "%d canali");
        m("Exit multi-view", "Salir de vista múltiple", "Quitter le multi-écrans", "Mehrfachansicht beenden", "Sair da multivisão", "Esci da multivisione");
        m("No more channels available", "No hay más canales disponibles", "Plus aucune chaîne disponible", "Keine weiteren Sender verfügbar", "Não há mais canais disponíveis", "Nessun altro canale disponibile");
        m("Open another channel first to use split screen", "Abre otro canal primero para usar la pantalla dividida", "Ouvrez d'abord une autre chaîne pour l'écran partagé", "Öffne zuerst einen weiteren Sender für den geteilten Bildschirm", "Abra outro canal primeiro para usar a tela dividida", "Apri prima un altro canale per usare lo schermo diviso");
        m("← →  switch sound", "← →  cambiar sonido", "← →  changer le son", "← →  Ton wechseln", "← →  trocar som", "← →  cambia audio");
        m("Hold OK  streams", "Mantén OK  canales", "OK maintenu  flux", "OK halten  Streams", "Segure OK  canais", "Tieni OK  canali");
        m("Change channel", "Cambiar canal", "Changer de chaîne", "Kanal wechseln", "Trocar canal", "Cambia canale");
        m("Pick a random channel for this pane", "Elige un canal al azar para esta vista", "Choisit une chaîne au hasard pour ce cadre", "Wählt einen zufälligen Sender für dieses Feld", "Escolhe um canal aleatório para esta tela", "Sceglie un canale a caso per questo riquadro");
        m("OK  change stream", "OK  cambiar canal", "OK  changer de flux", "OK  Stream wechseln", "OK  trocar canal", "OK  cambia canale");
        m("Hold OK  options", "Mantén OK  opciones", "OK maintenu  options", "OK halten  Optionen", "Segure OK  opções", "Tieni OK  opzioni");
        m("← →  switch tab  ·  OK  select  ·  BACK  close", "← →  pestañas  ·  OK  elegir  ·  ATRÁS  cerrar", "← →  onglets  ·  OK  choisir  ·  RETOUR  fermer", "← →  Reiter  ·  OK  wählen  ·  ZURÜCK  schließen", "← →  abas  ·  OK  escolher  ·  VOLTAR  fechar", "← →  schede  ·  OK  scegli  ·  INDIETRO  chiudi");
        m("List", "Lista", "Liste", "Liste", "Lista", "Elenco");
        m("Countries", "Países", "Pays", "Länder", "Países", "Paesi");
        m("Random", "Al azar", "Au hasard", "Zufall", "Aleatório", "A caso");
        m("Search channels…", "Buscar canales…", "Rechercher des chaînes…", "Sender suchen…", "Pesquisar canais…", "Cerca canali…");
        m("BACK  exit multi-view", "ATRÁS  salir", "RETOUR  quitter", "ZURÜCK  beenden", "VOLTAR  sair", "INDIETRO  esci");
        m("Add to favorites", "Añadir a favoritos", "Ajouter aux favoris", "Zu Favoriten hinzufügen", "Adicionar aos favoritos", "Aggiungi ai preferiti");
        m("Remove favorite", "Quitar favorito", "Retirer des favoris", "Favorit entfernen", "Remover favorito", "Rimuovi preferito");
        m("Backup & restore", "Copia y restauración", "Sauvegarde et restauration", "Sichern & Wiederherstellen", "Backup e restauração", "Backup e ripristino");
        m("Back up, restore or sync with another TV over Wi-Fi", "Haz copia, restaura o sincroniza con otro televisor por Wi-Fi", "Sauvegardez, restaurez ou synchronisez avec une autre TV en Wi-Fi", "Sichern, wiederherstellen oder über WLAN mit einem anderen Fernseher synchronisieren", "Faça backup, restaure ou sincronize com outra TV pelo Wi-Fi", "Fai il backup, ripristina o sincronizza con un'altra TV via Wi-Fi");
        m("From a phone or computer on the same Wi-Fi", "Desde un móvil u ordenador en el mismo Wi-Fi", "Depuis un téléphone ou un ordinateur sur le même Wi-Fi", "Von einem Handy oder Computer im selben WLAN", "De um celular ou computador no mesmo Wi-Fi", "Da un telefono o computer sullo stesso Wi-Fi");
        m("Open this address in a web browser to download or upload a backup file:", "Abre esta dirección en un navegador para descargar o subir una copia:", "Ouvrez cette adresse dans un navigateur pour télécharger ou envoyer une sauvegarde :", "Öffne diese Adresse im Browser, um eine Sicherung herunter- oder hochzuladen:", "Abra este endereço em um navegador para baixar ou enviar um backup:", "Apri questo indirizzo in un browser per scaricare o caricare un backup:");
        m("Sync from another TV", "Sincronizar desde otro televisor", "Synchroniser depuis une autre TV", "Von anderem Fernseher synchronisieren", "Sincronizar de outra TV", "Sincronizza da un'altra TV");
        m("Open Backup & restore on the other TV, then type its IP address here:", "Abre Copia y restauración en el otro televisor y escribe su IP aquí:", "Ouvrez Sauvegarde et restauration sur l'autre TV, puis tapez son adresse IP ici :", "Öffne Sichern & Wiederherstellen auf dem anderen Fernseher und gib dessen IP-Adresse ein:", "Abra Backup e restauração na outra TV e digite o endereço IP dela aqui:", "Apri Backup e ripristino sull'altra TV, poi inserisci qui il suo indirizzo IP:");
        m("Restore from TV", "Restaurar desde TV", "Restaurer depuis la TV", "Vom Fernseher wiederherstellen", "Restaurar da TV", "Ripristina dalla TV");
        m("Close", "Cerrar", "Fermer", "Schließen", "Fechar", "Chiudi");
        m("Not connected to Wi-Fi", "Sin conexión Wi-Fi", "Non connecté au Wi-Fi", "Nicht mit WLAN verbunden", "Não conectado ao Wi-Fi", "Non connesso al Wi-Fi");
        m("Couldn't start local backup server", "No se pudo iniciar el servidor local", "Impossible de démarrer le serveur local", "Lokaler Sicherungsserver konnte nicht gestartet werden", "Não foi possível iniciar o servidor local", "Impossibile avviare il server locale");
        m("Enter the other TV's IP address first", "Escribe primero la IP del otro televisor", "Saisissez d'abord l'adresse IP de l'autre TV", "Gib zuerst die IP-Adresse des anderen Fernsehers ein", "Digite primeiro o endereço IP da outra TV", "Inserisci prima l'indirizzo IP dell'altra TV");
        m("Connecting…", "Conectando…", "Connexion…", "Verbinden…", "Conectando…", "Connessione…");
        m("Backup restored", "Copia restaurada", "Sauvegarde restaurée", "Sicherung wiederhergestellt", "Backup restaurado", "Backup ripristinato");
        m("Couldn't restore from that address", "No se pudo restaurar desde esa dirección", "Impossible de restaurer depuis cette adresse", "Wiederherstellung von dieser Adresse fehlgeschlagen", "Não foi possível restaurar desse endereço", "Impossibile ripristinare da questo indirizzo");
        m("Category", "Categoría", "Catégorie", "Kategorie", "Categoria", "Categoria");
        m("All categories", "Todas las categorías", "Toutes les catégories", "Alle Kategorien", "Todas as categorias", "Tutte le categorie");
        m("Clear filters", "Quitar filtros", "Effacer les filtres", "Filter löschen", "Limpar filtros", "Rimuovi filtri");
        m("By country", "Por país", "Par pays", "Nach Land", "Por país", "Per paese");
        m("Search, favorites, recent, or by country", "Buscar, favoritos, recientes o por país", "Recherche, favoris, récents ou par pays", "Suche, Favoriten, Verlauf oder nach Land", "Pesquisa, favoritos, recentes ou por país", "Cerca, preferiti, recenti o per paese");
        m("↑ ↓  scroll", "↑ ↓  desplazar", "↑ ↓  faire défiler", "↑ ↓  blättern", "↑ ↓  rolar", "↑ ↓  scorri");
        m("↑ ↓ in full screen  ·  change channel", "↑ ↓ en pantalla completa  ·  cambiar de canal", "↑ ↓ en plein écran  ·  changer de chaîne", "↑ ↓ im Vollbild  ·  Sender wechseln", "↑ ↓ em tela cheia  ·  mudar de canal", "↑ ↓ a schermo intero  ·  cambia canale");
        m("Country", "País", "Pays", "Land", "País", "Paese");
        m("OK to open", "OK para abrir", "OK pour ouvrir", "OK zum Öffnen", "OK para abrir", "OK per aprire");
        m("1 channel", "1 canal", "1 chaîne", "1 Sender", "1 canal", "1 canale");
        m("%d channels", "%d canales", "%d chaînes", "%d Sender", "%d canais", "%d canali");
        m("1 station", "1 emisora", "1 station", "1 Sender", "1 estação", "1 stazione");
        m("%d stations", "%d emisoras", "%d stations", "%d Sender", "%d estações", "%d stazioni");
        m("1 country", "1 país", "1 pays", "1 Land", "1 país", "1 paese");
        m("%d countries", "%d países", "%d pays", "%d Länder", "%d países", "%d paesi");
        m("loading more…", "cargando más…", "chargement…", "lädt weitere…", "carregando mais…", "caricamento…");
        m("All", "Todo", "Tout", "Alle", "Tudo", "Tutti");
        m("Other", "Otros", "Autres", "Sonstige", "Outros", "Altro");
        m("Loading…", "Cargando…", "Chargement…", "Wird geladen…", "Carregando…", "Caricamento…");

        // ---- Mode switch
        m("Live TV", "TV en directo", "TV en direct", "Live-TV", "TV ao vivo", "TV in diretta");

        // ---- Loading, empty and error messages
        m("TV channels", "Canales de TV", "Chaînes TV", "TV-Sender", "Canais de TV", "Canali TV");
        m("Loading the channel list…\nThe first launch takes a little longer.", "Cargando la lista de canales…\nLa primera vez tarda un poco más.", "Chargement de la liste des chaînes…\nLe premier lancement est un peu plus long.", "Senderliste wird geladen…\nDer erste Start dauert etwas länger.", "Carregando a lista de canais…\nA primeira vez demora um pouco mais.", "Caricamento dell'elenco dei canali…\nIl primo avvio richiede un po' più di tempo.");
        m("Couldn't load the channel list.", "No se pudo cargar la lista de canales.", "Impossible de charger la liste des chaînes.", "Die Senderliste konnte nicht geladen werden.", "Não foi possível carregar a lista de canais.", "Impossibile caricare l'elenco dei canali.");
        m("Check the internet connection, then choose “Refresh channel list”.", "Revisa la conexión a internet y elige «Actualizar la lista de canales».", "Vérifiez la connexion internet, puis choisissez « Actualiser la liste des chaînes ».", "Prüfe die Internetverbindung und wähle dann „Senderliste aktualisieren“.", "Verifique a conexão com a internet e escolha “Atualizar a lista de canais”.", "Controlla la connessione a internet, poi scegli «Aggiorna l'elenco dei canali».");
        m("Loading radio stations…", "Cargando emisoras…", "Chargement des stations…", "Radiosender werden geladen…", "Carregando estações…", "Caricamento delle stazioni…");
        m("Sorting channels…", "Ordenando canales…", "Tri des chaînes…", "Sender werden sortiert…", "Organizando canais…", "Ordinamento dei canali…");
        m("Downloading the channel list (%s)…", "Descargando la lista de canales (%s)…", "Téléchargement de la liste des chaînes (%s)…", "Senderliste wird heruntergeladen (%s)…", "Baixando a lista de canais (%s)…", "Download dell'elenco dei canali (%s)…");
        m("No favorites yet.\nHold OK on a channel to add it here.", "Aún no hay favoritos.\nMantén OK en un canal para añadirlo aquí.", "Pas encore de favoris.\nMaintenez OK sur une chaîne pour l'ajouter ici.", "Noch keine Favoriten.\nHalte OK auf einem Sender gedrückt, um ihn hinzuzufügen.", "Nenhum favorito ainda.\nSegure OK em um canal para adicioná-lo aqui.", "Nessun preferito.\nTieni premuto OK su un canale per aggiungerlo qui.");
        m("No favorites yet.\nHold OK on a station to add it here.", "Aún no hay favoritos.\nMantén OK en una emisora para añadirla aquí.", "Pas encore de favoris.\nMaintenez OK sur une station pour l'ajouter ici.", "Noch keine Favoriten.\nHalte OK auf einem Sender gedrückt, um ihn hinzuzufügen.", "Nenhum favorito ainda.\nSegure OK em uma estação para adicioná-la aqui.", "Nessun preferito.\nTieni premuto OK su una stazione per aggiungerla qui.");
        m("No stations found.", "No se encontraron emisoras.", "Aucune station trouvée.", "Keine Sender gefunden.", "Nenhuma estação encontrada.", "Nessuna stazione trovata.");
        m("No channels here.", "No hay canales aquí.", "Aucune chaîne ici.", "Hier gibt es keine Sender.", "Nenhum canal aqui.", "Nessun canale qui.");
        m("No stations here.", "No hay emisoras aquí.", "Aucune station ici.", "Hier gibt es keine Sender.", "Nenhuma estação aqui.", "Nessuna stazione qui.");
        m("Couldn't load this list.\nCheck the internet connection and try again.", "No se pudo cargar esta lista.\nRevisa la conexión a internet e inténtalo de nuevo.", "Impossible de charger cette liste.\nVérifiez la connexion internet et réessayez.", "Diese Liste konnte nicht geladen werden.\nPrüfe die Internetverbindung und versuche es erneut.", "Não foi possível carregar esta lista.\nVerifique a conexão com a internet e tente de novo.", "Impossibile caricare questo elenco.\nControlla la connessione a internet e riprova.");
        m("Type a station or country name, then press Search.", "Escribe el nombre de una emisora o país y pulsa Buscar.", "Tapez le nom d'une station ou d'un pays, puis appuyez sur Rechercher.", "Gib einen Sender- oder Ländernamen ein und drücke Suchen.", "Digite o nome de uma estação ou país e pressione Pesquisar.", "Scrivi il nome di una stazione o di un paese, poi premi Cerca.");
        m("Type part of a channel or country name.", "Escribe parte del nombre de un canal o país.", "Tapez une partie du nom d'une chaîne ou d'un pays.", "Gib einen Teil eines Sender- oder Ländernamens ein.", "Digite parte do nome de um canal ou país.", "Scrivi parte del nome di un canale o di un paese.");
        m("No stations match “%s”.", "Ninguna emisora coincide con «%s».", "Aucune station ne correspond à « %s ».", "Keine Sender passen zu „%s“.", "Nenhuma estação corresponde a “%s”.", "Nessuna stazione corrisponde a «%s».");
        m("No channels or countries match “%s”.", "Ningún canal ni país coincide con «%s».", "Aucune chaîne ni aucun pays ne correspond à « %s ».", "Keine Sender oder Länder passen zu „%s“.", "Nenhum canal ou país corresponde a “%s”.", "Nessun canale o paese corrisponde a «%s».");
        m("Couldn't load the rest of this list", "No se pudo cargar el resto de la lista", "Impossible de charger la suite de la liste", "Der Rest der Liste konnte nicht geladen werden", "Não foi possível carregar o resto da lista", "Impossibile caricare il resto dell'elenco");
        m("Couldn't reach the radio directory", "No se pudo conectar con el directorio de radio", "Impossible de joindre l'annuaire radio", "Das Radioverzeichnis ist nicht erreichbar", "Não foi possível acessar o diretório de rádio", "Impossibile raggiungere l'elenco delle radio");
        m("The channel list is still loading", "La lista de canales aún se está cargando", "La liste des chaînes est encore en chargement", "Die Senderliste wird noch geladen", "A lista de canais ainda está carregando", "L'elenco dei canali è ancora in caricamento");
        m("The station list is still loading", "La lista de emisoras aún se está cargando", "La liste des stations est encore en chargement", "Die Senderliste wird noch geladen", "A lista de estações ainda está carregando", "L'elenco delle stazioni è ancora in caricamento");
        m("Couldn't load the map", "No se pudo cargar el mapa", "Impossible de charger la carte", "Die Karte konnte nicht geladen werden", "Não foi possível carregar o mapa", "Impossibile caricare la mappa");
        m("Added to favorites", "Añadido a favoritos", "Ajouté aux favoris", "Zu Favoriten hinzugefügt", "Adicionado aos favoritos", "Aggiunto ai preferiti");
        m("Removed from favorites", "Quitado de favoritos", "Retiré des favoris", "Aus Favoriten entfernt", "Removido dos favoritos", "Tolto dai preferiti");

        // ---- Playback
        m("Trying backup stream %d of %d…", "Probando la fuente de respaldo %d de %d…", "Essai du flux de secours %d sur %d…", "Versuche Ersatz-Stream %d von %d…", "Tentando a transmissão reserva %d de %d…", "Provo il flusso di riserva %d di %d…");
        m("This channel isn't working right now.\nIt may be offline or blocked in your region.", "Este canal no funciona ahora mismo.\nPuede estar caído o bloqueado en tu región.", "Cette chaîne ne fonctionne pas pour le moment.\nElle est peut-être hors ligne ou bloquée dans votre région.", "Dieser Sender funktioniert gerade nicht.\nEr ist evtl. offline oder in deiner Region gesperrt.", "Este canal não está funcionando agora.\nPode estar fora do ar ou bloqueado na sua região.", "Questo canale non funziona al momento.\nPotrebbe essere offline o bloccato nella tua zona.");
        m("This station isn't working right now.\nIt may be offline or blocked in your region.", "Esta emisora no funciona ahora mismo.\nPuede estar caída o bloqueada en tu región.", "Cette station ne fonctionne pas pour le moment.\nElle est peut-être hors ligne ou bloquée dans votre région.", "Dieser Sender funktioniert gerade nicht.\nEr ist evtl. offline oder in deiner Region gesperrt.", "Esta estação não está funcionando agora.\nPode estar fora do ar ou bloqueada na sua região.", "Questa stazione non funziona al momento.\nPotrebbe essere offline o bloccata nella tua zona.");
        m("Press ↑ or ↓ for another one.", "Pulsa ↑ o ↓ para otro.", "Appuyez sur ↑ ou ↓ pour en changer.", "Drücke ↑ oder ↓ für einen anderen.", "Pressione ↑ ou ↓ para outro.", "Premi ↑ o ↓ per un altro.");
        m("Paused  ·  press ▶ to resume", "En pausa  ·  pulsa ▶ para continuar", "En pause  ·  appuyez sur ▶ pour reprendre", "Pausiert  ·  ▶ drücken zum Fortsetzen", "Pausado  ·  pressione ▶ para continuar", "In pausa  ·  premi ▶ per riprendere");
        m("Stream %d of %d", "Fuente %d de %d", "Flux %d sur %d", "Stream %d von %d", "Transmissão %d de %d", "Flusso %d di %d");
        m("↑ ↓  change channel", "↑ ↓  cambiar de canal", "↑ ↓  changer de chaîne", "↑ ↓  Sender wechseln", "↑ ↓  mudar de canal", "↑ ↓  cambia canale");
        m("↑ ↓  change station", "↑ ↓  cambiar de emisora", "↑ ↓  changer de station", "↑ ↓  Sender wechseln", "↑ ↓  mudar de estação", "↑ ↓  cambia stazione");
        m("Hold OK  favorite", "Mantén OK  favorito", "OK maintenu  favori", "OK halten  Favorit", "Segure OK  favorito", "Tieni OK  preferito");
        m("BACK  guide", "ATRÁS  guía", "RETOUR  guide", "ZURÜCK  Übersicht", "VOLTAR  guia", "INDIETRO  guida");
        m("region-locked", "bloqueado por región", "bloqué par région", "regional gesperrt", "bloqueado por região", "bloccato per zona");

        // ---- Multi-view options and stream health
        m("Audio", "Audio", "Audio", "Audio", "Áudio", "Audio");
        m("Automatic", "Automática", "Automatique", "Automatisch", "Automática", "Automatica");
        m("Bottom left", "Abajo a la izquierda", "En bas à gauche", "Unten links", "Inferior esquerdo", "In basso a sinistra");
        m("Bottom right", "Abajo a la derecha", "En bas à droite", "Unten rechts", "Inferior direito", "In basso a destra");
        m("Buffer", "Búfer", "Tampon", "Puffer", "Buffer", "Buffer");
        m("Buffering", "Cargando búfer", "Mise en mémoire tampon", "Puffern", "Carregando", "Buffering");
        m("Codec", "Códec", "Codec", "Codec", "Codec", "Codec");
        m("Dropped frames", "Fotogramas perdidos", "Images perdues", "Verworfene Frames", "Quadros descartados", "Fotogrammi persi");
        m("Hidden", "Oculto", "Masqué", "Ausgeblendet", "Oculto", "Nascosto");
        m("feed stopped updating", "la señal dejó de actualizarse", "le flux ne se met plus à jour", "Feed wird nicht mehr aktualisiert", "o sinal parou de atualizar", "il flusso non si aggiorna più");
        m("Live delay", "Retraso en directo", "Retard du direct", "Live-Verzögerung", "Atraso ao vivo", "Ritardo diretta");
        m("Paused", "En pausa", "En pause", "Pausiert", "Em pausa", "In pausa");
        m("Playback details in a corner of each stream", "Datos de reproducción en una esquina de cada transmisión", "Détails de lecture dans un coin de chaque flux", "Wiedergabedetails in einer Ecke jedes Streams", "Detalhes da reprodução em um canto de cada transmissão", "Dettagli di riproduzione in un angolo di ogni stream");
        m("Playback error", "Error de reproducción", "Erreur de lecture", "Wiedergabefehler", "Erro de reprodução", "Errore di riproduzione");
        m("Playing", "Reproduciendo", "Lecture", "Wiedergabe", "Reproduzindo", "In riproduzione");
        m("Quality", "Calidad", "Qualité", "Qualität", "Qualidade", "Qualità");
        m("Shown", "Visible", "Affiché", "Angezeigt", "Visível", "Visibile");
        m("Stream health", "Estado de la transmisión", "État du flux", "Streamstatus", "Saúde da transmissão", "Stato dello stream");
        m("Stream health position", "Posición del estado de la transmisión", "Position de l'état du flux", "Position des Stream-Zustands", "Posição da saúde da transmissão", "Posizione dello stato dello stream");
        m("The corner where they appear", "La esquina donde aparecen", "Le coin où ils apparaissent", "Die Ecke, in der sie erscheinen", "O canto onde aparecem", "L'angolo in cui appaiono");
        m("The stream has ended.", "La transmisión ha terminado.", "Le stream est terminé.", "Der Stream ist beendet.", "A transmissão terminou.", "La diretta è terminata.");
        m("Time buffering", "Tiempo de búfer", "Temps de mise en mémoire tampon", "Pufferzeit", "Tempo de buffer", "Tempo di buffering");
        m("Top left", "Arriba a la izquierda", "En haut à gauche", "Oben links", "Superior esquerdo", "In alto a sinistra");
        m("Top right", "Arriba a la derecha", "En haut à droite", "Oben rechts", "Superior direito", "In alto a destra");
        m("Video", "Vídeo", "Vidéo", "Video", "Vídeo", "Video");
        m("Watch this one full screen", "Ver este directo a pantalla completa", "Regarder ce direct en plein écran", "Diesen im Vollbild ansehen", "Assistir esta em tela cheia", "Guarda questa a schermo intero");

        // ---- Search & browse and Settings sections
        m("Radio only", "Solo radio", "Radio uniquement", "Nur Radio", "Só rádio", "Solo radio");
        m("TV only", "Solo TV", "TV uniquement", "Nur TV", "Só TV", "Solo TV");
        m("Choose a country", "Elige un país", "Choisissez un pays", "Land wählen", "Escolha um país", "Scegli un paese");
        m("Search & browse", "Buscar y explorar", "Rechercher et parcourir", "Suchen & entdecken", "Pesquisar e explorar", "Cerca ed esplora");
        m("Recent searches", "Búsquedas recientes", "Recherches récentes", "Letzte Suchen", "Pesquisas recentes", "Ricerche recenti");
        m("About & updates", "Información y actualizaciones", "À propos et mises à jour", "Info & Updates", "Sobre e atualizações", "Info e aggiornamenti");
        m("Backup & data", "Copia y datos", "Sauvegarde et données", "Sicherung & Daten", "Backup e dados", "Backup e dati");
        m("Hold OK  ·  remove", "Mantén OK  ·  quitar", "Maintenir OK  ·  retirer", "OK halten  ·  entfernen", "Segure OK  ·  remover", "Tieni premuto OK  ·  rimuovi");
        m("OK  ·  narrow the results", "OK  ·  acotar los resultados", "OK  ·  affiner les résultats", "OK  ·  Ergebnisse eingrenzen", "OK  ·  filtrar os resultados", "OK  ·  restringi i risultati");
        m("OK  ·  search again", "OK  ·  buscar de nuevo", "OK  ·  relancer la recherche", "OK  ·  erneut suchen", "OK  ·  pesquisar de novo", "OK  ·  cerca di nuovo");
        m("← →  ·  pick a country", "← →  ·  elegir país", "← →  ·  choisir un pays", "← →  ·  Land wählen", "← →  ·  escolher país", "← →  ·  scegli un paese");
        m("OK or ← → to change  ·  BACK to go back", "OK o ← → para cambiar  ·  ATRÁS para volver", "OK ou ← → pour modifier  ·  RETOUR pour revenir", "OK oder ← → zum Ändern  ·  ZURÜCK zum Zurückgehen", "OK ou ← → para mudar  ·  VOLTAR para voltar", "OK o ← → per cambiare  ·  INDIETRO per tornare");

        // ---- Globe
        m("Pick a country", "Elige un país", "Choisissez un pays", "Wähle ein Land", "Escolha um país", "Scegli un paese");
        m("◀ ▲ ▼ ▶  next country", "◀ ▲ ▼ ▶  país siguiente", "◀ ▲ ▼ ▶  pays suivant", "◀ ▲ ▼ ▶  nächstes Land", "◀ ▲ ▼ ▶  próximo país", "◀ ▲ ▼ ▶  paese successivo");
        m("OK  open   ·   BACK  close", "OK  abrir   ·   ATRÁS  cerrar", "OK  ouvrir   ·   RETOUR  fermer", "OK  öffnen   ·   ZURÜCK  schließen", "OK  abrir   ·   VOLTAR  fechar", "OK  apri   ·   INDIETRO  chiudi");

        // ---- Settings
        m("OK or ← → to change  ·  BACK to close", "OK o ← → para cambiar  ·  ATRÁS para cerrar", "OK ou ← → pour modifier  ·  RETOUR pour fermer", "OK oder ← → zum Ändern  ·  ZURÜCK zum Schließen", "OK ou ← → para mudar  ·  VOLTAR para fechar", "OK o ← → per cambiare  ·  INDIETRO per chiudere");
        m("On", "Sí", "Oui", "An", "Sim", "Sì");
        m("Off", "No", "Non", "Aus", "Não", "No");
        m("Language", "Idioma", "Langue", "Sprache", "Idioma", "Lingua");
        m("Menu language", "Idioma de los menús", "Langue des menus", "Menüsprache", "Idioma dos menus", "Lingua dei menu");
        m("Language for menus and messages", "Idioma de los menús y mensajes", "Langue des menus et des messages", "Sprache für Menüs und Meldungen", "Idioma dos menus e mensagens", "Lingua di menu e messaggi");
        m("Device language", "Idioma del dispositivo", "Langue de l'appareil", "Gerätesprache", "Idioma do aparelho", "Lingua del dispositivo");
        m("Start-up", "Al iniciar", "Démarrage", "Start", "Ao abrir", "Avvio");
        m("Start in", "Empezar en", "Démarrer sur", "Starten mit", "Começar em", "Avvia in");
        m("Which mode WorldTV opens in", "En qué modo se abre WorldTV", "Le mode à l'ouverture de WorldTV", "In welchem Modus WorldTV startet", "Em qual modo o WorldTV abre", "La modalità con cui si apre WorldTV");
        m("Last used", "El último usado", "Le dernier utilisé", "Zuletzt verwendet", "O último usado", "L'ultima usata");
        m("Resume the last channel", "Reanudar el último canal", "Reprendre la dernière chaîne", "Letzten Sender fortsetzen", "Retomar o último canal", "Riprendi l'ultimo canale");
        m("Keep playing what was on when you left", "Sigue con lo que estabas viendo al salir", "Reprend ce qui passait quand vous êtes parti", "Spielt weiter, was beim Beenden lief", "Continua o que estava passando quando você saiu", "Continua ciò che era in onda quando sei uscito");
        m("Start in full screen", "Empezar en pantalla completa", "Démarrer en plein écran", "Im Vollbild starten", "Começar em tela cheia", "Avvia a schermo intero");
        m("When resuming, go straight to full screen", "Al reanudar, ir directo a pantalla completa", "À la reprise, passer directement en plein écran", "Beim Fortsetzen direkt ins Vollbild", "Ao retomar, ir direto para tela cheia", "Alla ripresa, passa subito a schermo intero");
        m("Browsing", "Navegación", "Navigation", "Navigation", "Navegação", "Navigazione");
        m("Fold the menu while browsing", "Plegar el menú al navegar", "Replier le menu pendant la navigation", "Menü beim Blättern einklappen", "Recolher o menu ao navegar", "Chiudi il menu durante la navigazione");
        m("Hide the left menu when you move into a list", "Oculta el menú izquierdo al entrar en una lista", "Masque le menu de gauche quand vous entrez dans une liste", "Blendet das linke Menü in einer Liste aus", "Esconde o menu da esquerda ao entrar em uma lista", "Nasconde il menu a sinistra quando entri in un elenco");
        m("Hide region-locked TV channels", "Ocultar canales bloqueados por región", "Masquer les chaînes bloquées par région", "Regional gesperrte Sender ausblenden", "Ocultar canais bloqueados por região", "Nascondi i canali bloccati per zona");
        m("Channels marked as working only in some countries", "Canales que solo funcionan en algunos países", "Chaînes qui ne fonctionnent que dans certains pays", "Sender, die nur in manchen Ländern funktionieren", "Canais que só funcionam em alguns países", "Canali che funzionano solo in alcuni paesi");
        m("Playback", "Reproducción", "Lecture", "Wiedergabe", "Reprodução", "Riproduzione");
        m("Sound in the preview", "Sonido en la vista previa", "Son dans l'aperçu", "Ton in der Vorschau", "Som na prévia", "Audio nell'anteprima");
        m("Turn off to hear sound only in full screen", "Desactívalo para oír sonido solo en pantalla completa", "Désactivez pour n'avoir le son qu'en plein écran", "Aus: Ton nur im Vollbild", "Desligue para ouvir o som só em tela cheia", "Disattiva per sentire l'audio solo a schermo intero");
        m("Give up on a stream after", "Abandonar una fuente tras", "Abandonner un flux après", "Stream aufgeben nach", "Desistir de uma transmissão após", "Abbandona un flusso dopo");
        m("How long to wait before trying the backup stream", "Cuánto esperar antes de probar la fuente de respaldo", "Délai avant d'essayer le flux de secours", "Wartezeit, bevor der Ersatz-Stream versucht wird", "Quanto esperar antes de tentar a transmissão reserva", "Quanto attendere prima di provare il flusso di riserva");
        m("%d seconds", "%d segundos", "%d secondes", "%d Sekunden", "%d segundos", "%d secondi");
        m("Channel info in full screen", "Info del canal en pantalla completa", "Infos de la chaîne en plein écran", "Senderinfo im Vollbild", "Informações do canal em tela cheia", "Info canale a schermo intero");
        m("How long the name stays up after changing channel", "Cuánto tiempo se ve el nombre al cambiar de canal", "Durée d'affichage du nom après un changement de chaîne", "Wie lange der Name nach dem Umschalten bleibt", "Quanto tempo o nome fica na tela ao mudar de canal", "Per quanto resta il nome dopo il cambio canale");
        m("Data", "Datos", "Données", "Daten", "Dados", "Dati");
        m("Refresh lists", "Actualizar listas", "Actualiser les listes", "Listen aktualisieren", "Atualizar listas", "Aggiorna gli elenchi");
        m("How often the TV and radio lists are downloaded again", "Cada cuánto se vuelven a descargar las listas de TV y radio", "Fréquence de téléchargement des listes TV et radio", "Wie oft die TV- und Radiolisten neu geladen werden", "Com que frequência as listas de TV e rádio são baixadas de novo", "Ogni quanto si riscaricano gli elenchi TV e radio");
        m("Every %d hours", "Cada %d horas", "Toutes les %d heures", "Alle %d Stunden", "A cada %d horas", "Ogni %d ore");
        m("Daily", "A diario", "Chaque jour", "Täglich", "Diariamente", "Ogni giorno");
        m("Every %d days", "Cada %d días", "Tous les %d jours", "Alle %d Tage", "A cada %d dias", "Ogni %d giorni");
        m("Weekly", "Cada semana", "Chaque semaine", "Wöchentlich", "Semanalmente", "Ogni settimana");
        m("Refresh lists now", "Actualizar listas ahora", "Actualiser les listes maintenant", "Listen jetzt aktualisieren", "Atualizar listas agora", "Aggiorna gli elenchi ora");
        m("Download the latest TV channels and radio stations", "Descarga los últimos canales de TV y emisoras de radio", "Télécharge les dernières chaînes TV et stations de radio", "Lädt die neuesten TV- und Radiosender", "Baixa os canais de TV e estações de rádio mais recentes", "Scarica gli ultimi canali TV e stazioni radio");
        m("Refresh", "Actualizar", "Actualiser", "Aktualisieren", "Atualizar", "Aggiorna");
        m("Refreshing the lists…", "Actualizando las listas…", "Actualisation des listes…", "Listen werden aktualisiert…", "Atualizando as listas…", "Aggiornamento degli elenchi…");
        // ---- Stats
        m("Stats", "Estadísticas", "Statistiques", "Statistik", "Estatísticas", "Statistiche");
        m("Time spent watching and listening on this TV  ·  BACK to close", "Tiempo de TV y radio en este televisor  ·  ATRÁS para cerrar", "Temps passé à regarder et écouter sur cette TV  ·  RETOUR pour fermer", "Seh- und Hörzeit auf diesem Fernseher  ·  ZURÜCK zum Schließen", "Tempo assistindo e ouvindo nesta TV  ·  VOLTAR para fechar", "Tempo di visione e ascolto su questa TV  ·  INDIETRO per chiudere");
        m("Watched in total", "Visto en total", "Temps total de visionnage", "Insgesamt gesehen", "Total assistido", "Visto in totale");
        m("Listened in total", "Escuchado en total", "Temps total d'écoute", "Insgesamt gehört", "Total ouvido", "Ascoltato in totale");
        m("Last 7 days", "Últimos 7 días", "7 derniers jours", "Letzte 7 Tage", "Últimos 7 dias", "Ultimi 7 giorni");
        m("Channels watched", "Canales vistos", "Chaînes regardées", "Gesehene Sender", "Canais assistidos", "Canali guardati");
        m("Stations listened to", "Emisoras escuchadas", "Stations écoutées", "Gehörte Sender", "Estações ouvidas", "Stazioni ascoltate");
        m("Most watched channels", "Canales más vistos", "Chaînes les plus regardées", "Meistgesehene Sender", "Canais mais assistidos", "Canali più visti");
        m("Most played stations", "Emisoras más escuchadas", "Stations les plus écoutées", "Meistgehörte Sender", "Estações mais ouvidas", "Stazioni più ascoltate");
        m("Top countries", "Países principales", "Pays les plus suivis", "Top-Länder", "Principais países", "Paesi principali");
        m("Nothing yet", "Nada todavía", "Rien pour l'instant", "Noch nichts", "Nada ainda", "Ancora niente");
        m("%d h %d min", "%d h %d min", "%d h %d min", "%d Std. %d Min.", "%d h %d min", "%d h %d min");
        m("%d min", "%d min", "%d min", "%d Min.", "%d min", "%d min");
        m("under a minute", "menos de un minuto", "moins d'une minute", "unter einer Minute", "menos de um minuto", "meno di un minuto");
        m("Stats are kept only on this TV.", "Las estadísticas solo se guardan en este televisor.", "Les statistiques restent sur cette TV.", "Die Statistik bleibt auf diesem Fernseher.", "As estatísticas ficam só nesta TV.", "Le statistiche restano solo su questa TV.");
        m("Clear stats", "Borrar estadísticas", "Effacer les statistiques", "Statistik löschen", "Limpar estatísticas", "Cancella le statistiche");
        m("Clears all watching and listening times", "Borra todos los tiempos de TV y radio", "Efface tous les temps de visionnage et d'écoute", "Löscht alle Seh- und Hörzeiten", "Apaga todos os tempos de TV e rádio", "Cancella tutti i tempi di visione e ascolto");
        m("Stats cleared", "Estadísticas borradas", "Statistiques effacées", "Statistik gelöscht", "Estatísticas apagadas", "Statistiche azzerate");

        // ---- Updates
        m("About", "Acerca de", "À propos", "Info", "Sobre", "Informazioni");
        m("Check for updates", "Buscar actualizaciones", "Rechercher des mises à jour", "Nach Updates suchen", "Verificar atualizações", "Cerca aggiornamenti");
        m("Installed version: %s", "Versión instalada: %s", "Version installée : %s", "Installierte Version: %s", "Versão instalada: %s", "Versione installata: %s");
        m("Version %s is available", "La versión %s está disponible", "La version %s est disponible", "Version %s ist verfügbar", "A versão %s está disponível", "È disponibile la versione %s");
        m("Check", "Buscar", "Vérifier", "Prüfen", "Verificar", "Verifica");
        m("Checking…", "Buscando…", "Vérification…", "Wird geprüft…", "Verificando…", "Verifica in corso…");
        m("Up to date", "Actualizada", "À jour", "Aktuell", "Atualizado", "Aggiornata");
        m("Install %s", "Instalar %s", "Installer %s", "%s installieren", "Instalar %s", "Installa %s");
        m("Downloading…", "Descargando…", "Téléchargement…", "Wird geladen…", "Baixando…", "Download in corso…");
        m("Couldn't check", "No se pudo comprobar", "Échec de la vérification", "Prüfung fehlgeschlagen", "Não foi possível verificar", "Verifica non riuscita");
        m("Couldn't install the update", "No se pudo instalar la actualización", "Impossible d'installer la mise à jour", "Update konnte nicht installiert werden", "Não foi possível instalar a atualização", "Impossibile installare l'aggiornamento");
        m("Try again", "Reintentar", "Réessayer", "Erneut versuchen", "Tentar de novo", "Riprova");

        m("Release notes", "Notas de la versión", "Notes de version", "Versionshinweise", "Notas da versão", "Note di rilascio");
        m("Update available", "Actualización disponible", "Mise à jour disponible", "Update verfügbar", "Atualização disponível", "Aggiornamento disponibile");
        m("WorldTV %s is ready to install. You have %s.", "WorldTV %s está lista para instalar. Tienes la %s.", "WorldTV %s est prête à être installée. Vous avez la %s.", "WorldTV %s kann installiert werden. Installiert ist %s.", "O WorldTV %s está pronto para instalar. Você tem a %s.", "WorldTV %s è pronta da installare. Hai la %s.");
        m("Install now", "Instalar ahora", "Installer maintenant", "Jetzt installieren", "Instalar agora", "Installa ora");
        m("Later", "Más tarde", "Plus tard", "Später", "Depois", "Più tardi");

        // ---- My channels / My stations
        m("My channels", "Mis canales", "Mes chaînes", "Meine Sender", "Meus canais", "I miei canali");
        m("My stations", "Mis emisoras", "Mes stations", "Meine Radiosender", "Minhas estações", "Le mie stazioni");
        m("Add a channel", "Añadir un canal", "Ajouter une chaîne", "Sender hinzufügen", "Adicionar um canal", "Aggiungi un canale");
        m("Add a station", "Añadir una emisora", "Ajouter une station", "Radiosender hinzufügen", "Adicionar uma estação", "Aggiungi una stazione");
        m("A stream link, or an .m3u playlist to add many at once", "Un enlace de emisión, o una lista .m3u para añadir muchos a la vez", "Un lien de flux, ou une liste .m3u pour en ajouter plusieurs d'un coup", "Ein Stream-Link oder eine .m3u-Liste, um viele auf einmal hinzuzufügen", "Um link de transmissão, ou uma lista .m3u para adicionar vários de uma vez", "Un link di streaming, o una playlist .m3u per aggiungerne molti insieme");
        m("A stream link (.mp3, .aac, .m3u8, .pls, .m3u)", "Un enlace de emisión (.mp3, .aac, .m3u8, .pls, .m3u)", "Un lien de flux (.mp3, .aac, .m3u8, .pls, .m3u)", "Ein Stream-Link (.mp3, .aac, .m3u8, .pls, .m3u)", "Um link de transmissão (.mp3, .aac, .m3u8, .pls, .m3u)", "Un link di streaming (.mp3, .aac, .m3u8, .pls, .m3u)");
        m("Name (optional)", "Nombre (opcional)", "Nom (facultatif)", "Name (optional)", "Nome (opcional)", "Nome (facoltativo)");
        m("Link (http:// or https://)", "Enlace (http:// o https://)", "Lien (http:// ou https://)", "Link (http:// oder https://)", "Link (http:// ou https://)", "Link (http:// o https://)");
        m("Save", "Guardar", "Enregistrer", "Speichern", "Salvar", "Salva");
        m("Cancel", "Cancelar", "Annuler", "Abbrechen", "Cancelar", "Annulla");
        m("Adding…", "Añadiendo…", "Ajout…", "Wird hinzugefügt…", "Adicionando…", "Aggiunta…");
        m("Added %s", "Añadido: %s", "Ajouté : %s", "Hinzugefügt: %s", "Adicionado: %s", "Aggiunto: %s");
        m("Added %d channels", "Se añadieron %d canales", "%d chaînes ajoutées", "%d Sender hinzugefügt", "%d canais adicionados", "%d canali aggiunti");
        m("Added %d stations", "Se añadieron %d emisoras", "%d stations ajoutées", "%d Radiosender hinzugefügt", "%d estações adicionadas", "%d stazioni aggiunte");
        m("Enter a link that starts with http:// or https://", "Escribe un enlace que empiece por http:// o https://", "Saisissez un lien commençant par http:// ou https://", "Gib einen Link ein, der mit http:// oder https:// beginnt", "Digite um link que comece com http:// ou https://", "Inserisci un link che inizi con http:// o https://");
        m("Couldn't read that link", "No se pudo leer ese enlace", "Impossible de lire ce lien", "Dieser Link konnte nicht gelesen werden", "Não foi possível ler esse link", "Impossibile leggere quel link");
        m("Removed %s", "Eliminado: %s", "Supprimé : %s", "Entfernt: %s", "Removido: %s", "Rimosso: %s");

        m("Sort lists", "Ordenar listas", "Trier les listes", "Listen sortieren", "Ordenar listas", "Ordina gli elenchi");
        m("Most popular", "Más populares", "Les plus populaires", "Am beliebtesten", "Mais populares", "Più popolari");
        m("A–Z", "A–Z", "A–Z", "A–Z", "A–Z", "A–Z");

        // ---- On-screen key hints
        m("OK  ·  open", "OK  ·  abrir", "OK  ·  ouvrir", "OK  ·  öffnen", "OK  ·  abrir", "OK  ·  apri");
        m("→  ·  go into the list", "→  ·  entrar en la lista", "→  ·  aller dans la liste", "→  ·  in die Liste", "→  ·  entrar na lista", "→  ·  vai all'elenco");
        m("BACK  ·  exit", "ATRÁS  ·  salir", "RETOUR  ·  quitter", "ZURÜCK  ·  beenden", "VOLTAR  ·  sair", "INDIETRO  ·  esci");
        m("←  ·  show the menu", "←  ·  mostrar el menú", "←  ·  afficher le menu", "←  ·  Menü zeigen", "←  ·  mostrar o menu", "←  ·  mostra il menu");
        m("←  ·  back to the menu", "←  ·  volver al menú", "←  ·  retour au menu", "←  ·  zurück zum Menü", "←  ·  voltar ao menu", "←  ·  torna al menu");
        m("↑ at the top  ·  category filters", "↑ arriba del todo  ·  filtros por categoría", "↑ tout en haut  ·  filtres par catégorie", "↑ ganz oben  ·  Kategoriefilter", "↑ no topo  ·  filtros por categoria", "↑ in cima  ·  filtri per categoria");
        m("Hold ↑  ·  top of the list", "Mantén ↑  ·  inicio de la lista", "↑ maintenu  ·  haut de la liste", "↑ halten  ·  Listenanfang", "Segure ↑  ·  topo da lista", "Tieni premuto ↑  ·  inizio dell'elenco");
        m("Hold OK  ·  remove from this list", "Mantén OK  ·  quitar de esta lista", "OK maintenu  ·  retirer de cette liste", "OK halten  ·  aus dieser Liste entfernen", "Segure OK  ·  remover desta lista", "Tieni premuto OK  ·  togli da questo elenco");
        m("← →  ·  pick a category", "← →  ·  elegir categoría", "← →  ·  choisir une catégorie", "← →  ·  Kategorie wählen", "← →  ·  escolher categoria", "← →  ·  scegli una categoria");
        m("OK  ·  show only this category", "OK  ·  mostrar solo esta categoría", "OK  ·  n'afficher que cette catégorie", "OK  ·  nur diese Kategorie zeigen", "OK  ·  mostrar só esta categoria", "OK  ·  mostra solo questa categoria");
        m("↓  ·  back to the list", "↓  ·  volver a la lista", "↓  ·  retour à la liste", "↓  ·  zurück zur Liste", "↓  ·  voltar à lista", "↓  ·  torna all'elenco");
        m("OK  ·  switch between TV and Radio", "OK  ·  cambiar entre TV y Radio", "OK  ·  passer de la TV à la radio", "OK  ·  zwischen TV und Radio wechseln", "OK  ·  alternar entre TV e Rádio", "OK  ·  passa tra TV e Radio");
        m("↑  ·  🔍 search and 🌍 globe", "↑  ·  🔍 buscar y 🌍 globo", "↑  ·  🔍 recherche et 🌍 globe", "↑  ·  🔍 Suche und 🌍 Globus", "↑  ·  🔍 pesquisa e 🌍 globo", "↑  ·  🔍 cerca e 🌍 globo");
        m("↓  ·  back to the menu", "↓  ·  volver al menú", "↓  ·  retour au menu", "↓  ·  zurück zum Menü", "↓  ·  voltar ao menu", "↓  ·  torna al menu");
        m("OK  ·  search", "OK  ·  buscar", "OK  ·  rechercher", "OK  ·  suchen", "OK  ·  pesquisar", "OK  ·  cerca");
        m("OK  ·  open the globe", "OK  ·  abrir el globo", "OK  ·  ouvrir le globe", "OK  ·  Globus öffnen", "OK  ·  abrir o globo", "OK  ·  apri il globo");
        m("↓  ·  TV / Radio switch", "↓  ·  selector TV / Radio", "↓  ·  choix TV / Radio", "↓  ·  TV-/Radio-Schalter", "↓  ·  seletor TV / Rádio", "↓  ·  selettore TV / Radio");
        m("Type a name, then ✓ on the keyboard", "Escribe un nombre y pulsa ✓ en el teclado", "Tapez un nom, puis ✓ sur le clavier", "Namen eingeben, dann ✓ auf der Tastatur", "Digite um nome e depois ✓ no teclado", "Scrivi un nome, poi ✓ sulla tastiera");
        m("↓  ·  results", "↓  ·  resultados", "↓  ·  résultats", "↓  ·  Ergebnisse", "↓  ·  resultados", "↓  ·  risultati");

        m("Radio popularity uses listener counts; TV has none, so it uses your viewing", "La popularidad de la radio usa las escuchas; la TV no tiene datos, así que usa lo que ves", "La popularité radio vient des écoutes ; la TV n'en a pas, donc vos visionnages servent", "Radio-Beliebtheit nach Aufrufen; für TV gibt es keine Daten, daher zählt, was du siehst", "A popularidade do rádio usa a audiência; a TV não tem dados, então usa o que você assiste", "La popolarità radio usa gli ascolti; la TV non ne ha, quindi conta ciò che guardi");
        m("Most played by you", "Lo que más reproduces", "Les plus lus par vous", "Am meisten von dir gespielt", "Mais tocados por você", "I più riprodotti da te");
        m("Closed captions", "Subtítulos", "Sous-titres", "Untertitel", "Legendas", "Sottotitoli");
        m("Shown when a channel includes them", "Se muestran cuando el canal los incluye", "Affichés quand la chaîne en propose", "Werden gezeigt, wenn der Sender welche hat", "Exibidas quando o canal as inclui", "Mostrati quando il canale li include");
        m("Same as the TV", "Como el televisor", "Comme la TV", "Wie am Fernseher", "Igual à TV", "Come la TV");
        m("Clear favorites", "Borrar favoritos", "Effacer les favoris", "Favoriten löschen", "Limpar favoritos", "Cancella i preferiti");
        m("No favorites saved", "No hay favoritos guardados", "Aucun favori enregistré", "Keine Favoriten gespeichert", "Nenhum favorito salvo", "Nessun preferito salvato");
        m("Removes all %d TV and radio favorites", "Quita los %d favoritos de TV y radio", "Retire les %d favoris TV et radio", "Entfernt alle %d TV- und Radio-Favoriten", "Remove os %d favoritos de TV e rádio", "Rimuove tutti i %d preferiti TV e radio");
        m("Clear", "Borrar", "Effacer", "Löschen", "Limpar", "Cancella");
        m("Press OK again", "Pulsa OK otra vez", "Appuyez à nouveau sur OK", "Nochmal OK drücken", "Pressione OK de novo", "Premi di nuovo OK");
        m("Favorites cleared", "Favoritos borrados", "Favoris effacés", "Favoriten gelöscht", "Favoritos limpos", "Preferiti cancellati");
        m("TV channels: iptv-org  ·  Radio: radio-browser.info", "Canales de TV: iptv-org  ·  Radio: radio-browser.info", "Chaînes TV : iptv-org  ·  Radio : radio-browser.info", "TV-Sender: iptv-org  ·  Radio: radio-browser.info", "Canais de TV: iptv-org  ·  Rádio: radio-browser.info", "Canali TV: iptv-org  ·  Radio: radio-browser.info");
        m("WorldTV hosts no video or audio; it only plays publicly listed streams.", "WorldTV no aloja vídeo ni audio; solo reproduce fuentes públicas.", "WorldTV n'héberge ni vidéo ni audio ; il lit seulement des flux publics.", "WorldTV hostet weder Video noch Audio, sondern spielt nur öffentlich gelistete Streams.", "O WorldTV não hospeda vídeo nem áudio; só toca transmissões públicas.", "WorldTV non ospita video né audio; riproduce solo flussi pubblici.");

        // ---- TV categories (iptv-org)
        m("Animation", "Animación", "Animation", "Animation", "Animação", "Animazione");
        m("Auto", "Motor", "Auto", "Auto", "Automóveis", "Motori");
        m("Business", "Negocios", "Économie", "Wirtschaft", "Negócios", "Economia");
        m("Classic", "Clásicos", "Classiques", "Klassiker", "Clássicos", "Classici");
        m("Comedy", "Comedia", "Comédie", "Comedy", "Comédia", "Commedia");
        m("Cooking", "Cocina", "Cuisine", "Kochen", "Culinária", "Cucina");
        m("Culture", "Cultura", "Culture", "Kultur", "Cultura", "Cultura");
        m("Documentary", "Documentales", "Documentaires", "Dokumentationen", "Documentários", "Documentari");
        m("Education", "Educación", "Éducation", "Bildung", "Educação", "Istruzione");
        m("Entertainment", "Entretenimiento", "Divertissement", "Unterhaltung", "Entretenimento", "Intrattenimento");
        m("Family", "Familia", "Famille", "Familie", "Família", "Famiglia");
        m("General", "Generalistas", "Généralistes", "Allgemein", "Variedades", "Generalisti");
        m("Interactive", "Interactivos", "Interactif", "Interaktiv", "Interativos", "Interattivi");
        m("Kids", "Infantil", "Jeunesse", "Kinder", "Infantil", "Bambini");
        m("Legislative", "Legislativo", "Parlementaire", "Parlament", "Legislativo", "Parlamento");
        m("Lifestyle", "Estilo de vida", "Art de vivre", "Lifestyle", "Estilo de vida", "Lifestyle");
        m("Movies", "Películas", "Films", "Filme", "Filmes", "Film");
        m("Music", "Música", "Musique", "Musik", "Música", "Musica");
        m("News", "Noticias", "Infos", "Nachrichten", "Notícias", "Notizie");
        m("Outdoor", "Aire libre", "Plein air", "Outdoor", "Ar livre", "All'aperto");
        m("Public", "Públicos", "Service public", "Öffentlich-rechtlich", "Públicos", "Servizio pubblico");
        m("Relax", "Relax", "Détente", "Entspannung", "Relaxar", "Relax");
        m("Religious", "Religión", "Religion", "Religion", "Religião", "Religione");
        m("Science", "Ciencia", "Sciences", "Wissenschaft", "Ciência", "Scienza");
        m("Series", "Series", "Séries", "Serien", "Séries", "Serie");
        m("Shop", "Compras", "Téléachat", "Shopping", "Compras", "Televendite");
        m("Sports", "Deportes", "Sport", "Sport", "Esportes", "Sport");
        m("Travel", "Viajes", "Voyage", "Reisen", "Viagem", "Viaggi");
        m("Weather", "El tiempo", "Météo", "Wetter", "Tempo", "Meteo");

        // ---- Radio genres (News, Sports and Kids are shared with the TV categories above)
        m("Talk", "Tertulia", "Débats", "Talk", "Programas falados", "Talk");
        m("Pop", "Pop", "Pop", "Pop", "Pop", "Pop");
        m("Hits & top 40", "Éxitos y top 40", "Tubes et top 40", "Hits & Top 40", "Sucessos e top 40", "Successi e top 40");
        m("Rock", "Rock", "Rock", "Rock", "Rock", "Rock");
        m("Metal", "Metal", "Métal", "Metal", "Metal", "Metal");
        m("Country music", "Música country", "Country", "Country", "Música country", "Musica country");
        m("Oldies & classics", "Clásicos de siempre", "Rétro et classiques", "Oldies & Klassiker", "Antigas e clássicas", "Oldies e classici");
        m("Dance & electronic", "Dance y electrónica", "Dance et électro", "Dance & Elektro", "Dance e eletrônica", "Dance ed elettronica");
        m("Hip-hop & rap", "Hip-hop y rap", "Hip-hop et rap", "Hip-Hop & Rap", "Hip-hop e rap", "Hip-hop e rap");
        m("R&B & soul", "R&B y soul", "R&B et soul", "R&B & Soul", "R&B e soul", "R&B e soul");
        m("Jazz", "Jazz", "Jazz", "Jazz", "Jazz", "Jazz");
        m("Blues", "Blues", "Blues", "Blues", "Blues", "Blues");
        m("Classical", "Clásica", "Classique", "Klassik", "Clássica", "Classica");
        m("Latin", "Latina", "Latino", "Latin", "Latina", "Latina");
        m("Reggae", "Reggae", "Reggae", "Reggae", "Reggae", "Reggae");
        m("Christian & gospel", "Cristiana y gospel", "Chrétienne et gospel", "Christlich & Gospel", "Cristã e gospel", "Cristiana e gospel");
        m("Chill & lounge", "Chill y lounge", "Chill et lounge", "Chill & Lounge", "Chill e lounge", "Chill e lounge");
        m("World & folk", "Músicas del mundo y folk", "Musiques du monde et folk", "Weltmusik & Folk", "Música do mundo e folk", "World e folk");

        I18nAsia.load();
    }

    private I18n() {
    }
}
