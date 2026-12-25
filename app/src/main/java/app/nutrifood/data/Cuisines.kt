package app.nutrifood.data

import kotlin.random.Random

/**
 * Cuisines du monde : le nom utilisé dans les recettes (« italienne »), le pays, son drapeau et la couleur de sa tuile.
 * Une seule table pour l'appli et le site : tools/build-data.mjs la copie vers web/js/cuisines.gen.js.
 */
data class Cuisine(val name: String, val iso: String?, val place: String, val tone: Long)

object Cuisines {
    /** nom|code du pays (vide : région ou tradition, sans drapeau)|nom affiché|couleur de la tuile, assez foncée pour un texte blanc */
    const val SOURCE = """
sud-africaine|ZA|Afrique du Sud|1F7556
albanaise|AL|Albanie|A82A2A
algérienne|DZ|Algérie|1F7A4A
allemande|DE|Allemagne|4A4A50
argentine|AR|Argentine|2B739F
arménienne|AM|Arménie
australienne|AU|Australie|27407F
autrichienne|AT|Autriche|B0303A
azerbaïdjanaise|AZ|Azerbaïdjan
bangladaise|BD|Bangladesh
belge|BE|Belgique|5A4A2A
birmane|MM|Birmanie
bolivienne|BO|Bolivie
brésilienne|BR|Brésil|1E7A3C
bulgare|BG|Bulgarie|2C7655
cambodgienne|KH|Cambodge
canadienne|CA|Canada|B72B2B
chilienne|CL|Chili|34519B
chinoise|CN|Chine|BF2B22
chypriote|CY|Chypre
colombienne|CO|Colombie|7D6300
comorienne|KM|Comores
coréenne|KR|Corée|3A4F8F
costaricienne|CR|Costa Rica
ivoirienne|CI|Côte d'Ivoire|B0560F
croate|HR|Croatie
cubaine|CU|Cuba
danoise|DK|Danemark|B32F3C
égyptienne|EG|Égypte
équatorienne|EC|Équateur
espagnole|ES|Espagne|B8371F
estonienne|EE|Estonie
américaine|US|États-Unis|2F4B8F
éthiopienne|ET|Éthiopie
finlandaise|FI|Finlande|2A5A9C
française|FR|France|2B55A8
gambienne|GM|Gambie
grecque|GR|Grèce|1F66B0
guatémaltèque|GT|Guatemala|2A73A0
hongroise|HU|Hongrie|3D7747
indienne|IN|Inde|B8500F
indonésienne|ID|Indonésie|B23A3A
iranienne|IR|Iran|2D784B
irlandaise|IE|Irlande|28784B
israélienne|IL|Israël|2A5FB0
italienne|IT|Italie|1F7F3B
jamaïcaine|JM|Jamaïque|3A6B1F
japonaise|JP|Japon|A8324A
libanaise|LB|Liban|2D7647
lituanienne|LT|Lituanie
malaisienne|MY|Malaisie|2F4A93
marocaine|MA|Maroc|A82C34
mexicaine|MX|Mexique|1F7247
mongole|MN|Mongolie
népalaise|NP|Népal
nicaraguayenne|NI|Nicaragua
nigériane|NG|Nigeria|1F7A4C
norvégienne|NO|Norvège|A52D3D
calédonienne|NC|Nouvelle-Calédonie
néo-zélandaise|NZ|Nouvelle-Zélande
pakistanaise|PK|Pakistan
néerlandaise|NL|Pays-Bas|2F4F8F
péruvienne|PE|Pérou|B3262E
philippine|PH|Philippines|2A56A8
polonaise|PL|Pologne|B5374F
polynésienne|PF|Polynésie|B0423A
portoricaine|PR|Porto Rico|3458A8
portugaise|PT|Portugal|1F6F43
roumaine|RO|Roumanie|2F4F9A
britannique|GB|Royaume-Uni|2A3F7E
russe|RU|Russie|3556A0
salvadorienne|SV|Salvador
serbe|RS|Serbie
slovène|SI|Slovénie
somalienne|SO|Somalie
suédoise|SE|Suède|1D5F9E
suisse|CH|Suisse|BE2E2E
surinamaise|SR|Suriname
tahitienne|PF|Tahiti|B0423A
tanzanienne|TZ|Tanzanie
tchadienne|TD|Tchad
tchèque|CZ|Tchéquie|2F5694
thaïlandaise|TH|Thaïlande|3A3F86
togolaise|TG|Togo
trinidadienne|TT|Trinité-et-Tobago|A3282F
tunisienne|TN|Tunisie
turque|TR|Turquie|B8282C
ukrainienne|UA|Ukraine|2C66B5
vénézuélienne|VE|Venezuela|8C2F45
vietnamienne|VN|Vietnam|B8291F
africaine||Afrique
est-africaine||Afrique de l'Est
antillaise||Antilles
asiatique||Asie
berbère||Cuisine berbère
juive||Cuisine juive
hawaïenne||Hawaï
maghrébine||Maghreb
méditerranéenne||Méditerranée
arabe||Monde arabe
québécoise||Québec
tibétaine||Tibet
"""
    private const val TONE = 0xFF56606E

    val all: Map<String, Cuisine> by lazy {
        SOURCE.trim().lines().map { it.split('|') }.associate { p ->
            p[0] to Cuisine(p[0], p[1].ifEmpty { null }, p[2], p.getOrNull(3)?.let { 0xFF000000 or it.toLong(16) } ?: TONE)
        }
    }

    /** Une cuisine absente de la table (écrite dans une recette personnelle) garde son nom, sans drapeau. */
    fun of(name: String): Cuisine = all[name] ?: Cuisine(name, null, name.replaceFirstChar { it.uppercase() }, TONE)

    /** Nombre de recettes de chaque cuisine. */
    fun counts(recipes: List<Recipe>): Map<String, Int> = recipes.mapNotNull { it.origins.firstOrNull() }.groupingBy { it }.eachCount()

    /** Pays montrés au hasard : seulement ceux qui ont un drapeau et assez de recettes pour avoir le choix. */
    fun pick(counts: Map<String, Int>, seed: Long, n: Int): List<Cuisine> =
        counts.filter { it.value >= MIN }.keys.sorted().map(::of).filter { it.iso != null }.shuffled(Random(seed)).take(n)

    const val MIN = 5
}
