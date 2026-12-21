package com.multiapp.data

/**
 * What is in a photo for the Galerie search („Dinge“, „Tiere“; pick 7A): the 1000 ImageNet classes of MobileNetV2
 * (opencv_zoo's image_classification_mobilenetv2_2022apr_int8.onnx, run by OpenCV dnn) turned into German search words.
 * A word's score is the sum of its classes' probabilities (all dog breeds together make „Hund“), so general words are
 * sure even when the model can't tell two breeds apart. Pure Kotlin (unit-tested); the model runs in [PhotoIndex].
 */
object ImageLabels {
    /** A word counts from this summed probability (ML Kit's labels needed 0.7 of their own confidence before). */
    const val MIN = 0.3f
    /** at most this many words per photo (as before) */
    const val MAX = 8
    /** classes 0–397 of ImageNet are animals */
    private const val LAST_ANIMAL = 397

    /** ImageNet class name and its German words, one line per class in the model's order (tab between). */
    private val TABLE = """
tench	Fisch
goldfish	Fisch,Goldfisch
great white shark	Fisch,Hai
tiger shark	Fisch,Hai
hammerhead	Fisch,Hai
electric ray	Fisch,Rochen
stingray	Fisch,Rochen
cock	Vogel,Huhn
hen	Vogel,Huhn
ostrich	Vogel,Strauß
brambling	Vogel
goldfinch	Vogel
house finch	Vogel
junco	Vogel
indigo bunting	Vogel
robin	Vogel,Rotkehlchen
bulbul	Vogel
jay	Vogel
magpie	Vogel,Elster
chickadee	Vogel
water ouzel	Vogel
kite	Vogel,Greifvogel
bald eagle	Vogel,Greifvogel,Adler
vulture	Vogel,Greifvogel
great grey owl	Vogel,Eule
European fire salamander	Amphibie,Salamander
common newt	Amphibie,Salamander
eft	Amphibie,Salamander
spotted salamander	Amphibie,Salamander
axolotl	Amphibie
bullfrog	Frosch
tree frog	Frosch
tailed frog	Frosch
loggerhead	Schildkröte,Reptil
leatherback turtle	Schildkröte,Reptil
mud turtle	Schildkröte,Reptil
terrapin	Schildkröte,Reptil
box turtle	Schildkröte,Reptil
banded gecko	Eidechse,Reptil
common iguana	Eidechse,Reptil,Leguan
American chameleon	Eidechse,Reptil,Chamäleon
whiptail	Eidechse,Reptil
agama	Eidechse,Reptil
frilled lizard	Eidechse,Reptil
alligator lizard	Eidechse,Reptil
Gila monster	Eidechse,Reptil
green lizard	Eidechse,Reptil
African chameleon	Eidechse,Reptil,Chamäleon
Komodo dragon	Eidechse,Reptil
African crocodile	Krokodil,Reptil
American alligator	Krokodil,Reptil
triceratops	Dinosaurier
thunder snake	Schlange,Reptil
ringneck snake	Schlange,Reptil
hognose snake	Schlange,Reptil
green snake	Schlange,Reptil
king snake	Schlange,Reptil
garter snake	Schlange,Reptil
water snake	Schlange,Reptil
vine snake	Schlange,Reptil
night snake	Schlange,Reptil
boa constrictor	Schlange,Reptil
rock python	Schlange,Reptil
Indian cobra	Schlange,Reptil
green mamba	Schlange,Reptil
sea snake	Schlange,Reptil
horned viper	Schlange,Reptil
diamondback	Schlange,Reptil
sidewinder	Schlange,Reptil
trilobite	Fossil
harvestman	Spinne
scorpion	Spinne,Skorpion
black and gold garden spider	Spinne
barn spider	Spinne
garden spider	Spinne
black widow	Spinne
tarantula	Spinne
wolf spider	Spinne
tick	Zecke,Insekt
centipede	Tausendfüßer
black grouse	Vogel
ptarmigan	Vogel
ruffed grouse	Vogel
prairie chicken	Vogel
peacock	Vogel,Pfau
quail	Vogel
partridge	Vogel
African grey	Vogel,Papagei
macaw	Vogel,Papagei
sulphur-crested cockatoo	Vogel,Papagei
lorikeet	Vogel,Papagei
coucal	Vogel
bee eater	Vogel
hornbill	Vogel
hummingbird	Vogel,Kolibri
jacamar	Vogel
toucan	Vogel,Tukan
drake	Vogel,Ente
red-breasted merganser	Vogel,Ente
goose	Vogel,Gans
black swan	Vogel,Schwan
tusker	Elefant
echidna	Ameisenigel
platypus	Schnabeltier
wallaby	Känguru
koala	Koala
wombat	Wombat
jellyfish	Qualle
sea anemone	Seeanemone
brain coral	Koralle
flatworm	Wurm
nematode	Wurm
conch	Muschel
snail	Schnecke
slug	Schnecke
sea slug	Meeresschnecke
chiton	Meerestier
chambered nautilus	Muschel
Dungeness crab	Krebs,Krabbe
rock crab	Krebs,Krabbe
fiddler crab	Krebs,Krabbe
king crab	Krebs,Krabbe
American lobster	Hummer,Krebs
spiny lobster	Hummer,Krebs
crayfish	Krebs
hermit crab	Krebs,Krabbe
isopod	Assel
white stork	Vogel,Storch
black stork	Vogel,Storch
spoonbill	Vogel
flamingo	Vogel,Flamingo
little blue heron	Vogel,Reiher
American egret	Vogel,Reiher
bittern	Vogel,Reiher
crane	Vogel,Kranich
limpkin	Vogel
European gallinule	Vogel
American coot	Vogel
bustard	Vogel
ruddy turnstone	Vogel
red-backed sandpiper	Vogel
redshank	Vogel
dowitcher	Vogel
oystercatcher	Vogel
pelican	Vogel,Pelikan
king penguin	Vogel,Pinguin
albatross	Vogel,Möwe
grey whale	Wal
killer whale	Wal,Orca
dugong	Seekuh
sea lion	Robbe,Seelöwe
Chihuahua	Hund,Haustier,Chihuahua
Japanese spaniel	Hund,Haustier,Spaniel
Maltese dog	Hund,Haustier,Malteser
Pekinese	Hund,Haustier,Pekinese
Shih-Tzu	Hund,Haustier,Shih Tzu
Blenheim spaniel	Hund,Haustier,Spaniel
papillon	Hund,Haustier,Papillon
toy terrier	Hund,Haustier,Terrier
Rhodesian ridgeback	Hund,Haustier
Afghan hound	Hund,Haustier
basset	Hund,Haustier,Basset
beagle	Hund,Haustier,Beagle
bloodhound	Hund,Haustier
bluetick	Hund,Haustier
black-and-tan coonhound	Hund,Haustier
Walker hound	Hund,Haustier
English foxhound	Hund,Haustier
redbone	Hund,Haustier
borzoi	Hund,Haustier,Barsoi
Irish wolfhound	Hund,Haustier
Italian greyhound	Hund,Haustier,Windhund
whippet	Hund,Haustier,Windhund
Ibizan hound	Hund,Haustier
Norwegian elkhound	Hund,Haustier
otterhound	Hund,Haustier
Saluki	Hund,Haustier,Windhund
Scottish deerhound	Hund,Haustier
Weimaraner	Hund,Haustier,Weimaraner
Staffordshire bullterrier	Hund,Haustier,Staffordshire Terrier
American Staffordshire terrier	Hund,Haustier,Staffordshire Terrier
Bedlington terrier	Hund,Haustier,Terrier
Border terrier	Hund,Haustier,Terrier
Kerry blue terrier	Hund,Haustier,Terrier
Irish terrier	Hund,Haustier,Terrier
Norfolk terrier	Hund,Haustier,Terrier
Norwich terrier	Hund,Haustier,Terrier
Yorkshire terrier	Hund,Haustier,Yorkshire Terrier
wire-haired fox terrier	Hund,Haustier,Terrier
Lakeland terrier	Hund,Haustier,Terrier
Sealyham terrier	Hund,Haustier,Terrier
Airedale	Hund,Haustier,Airedale Terrier
cairn	Hund,Haustier
Australian terrier	Hund,Haustier,Terrier
Dandie Dinmont	Hund,Haustier
Boston bull	Hund,Haustier
miniature schnauzer	Hund,Haustier,Schnauzer
giant schnauzer	Hund,Haustier,Schnauzer
standard schnauzer	Hund,Haustier,Schnauzer
Scotch terrier	Hund,Haustier,Terrier
Tibetan terrier	Hund,Haustier,Terrier
silky terrier	Hund,Haustier,Terrier
soft-coated wheaten terrier	Hund,Haustier,Terrier
West Highland white terrier	Hund,Haustier,West Highland Terrier
Lhasa	Hund,Haustier
flat-coated retriever	Hund,Haustier,Retriever
curly-coated retriever	Hund,Haustier,Retriever
golden retriever	Hund,Haustier,Golden Retriever
Labrador retriever	Hund,Haustier,Labrador
Chesapeake Bay retriever	Hund,Haustier,Retriever
German short-haired pointer	Hund,Haustier,Vorstehhund
vizsla	Hund,Haustier
English setter	Hund,Haustier
Irish setter	Hund,Haustier
Gordon setter	Hund,Haustier
Brittany spaniel	Hund,Haustier,Spaniel
clumber	Hund,Haustier
English springer	Hund,Haustier
Welsh springer spaniel	Hund,Haustier,Spaniel
cocker spaniel	Hund,Haustier,Cocker Spaniel
Sussex spaniel	Hund,Haustier,Spaniel
Irish water spaniel	Hund,Haustier,Spaniel
kuvasz	Hund,Haustier
schipperke	Hund,Haustier
groenendael	Hund,Haustier,Schäferhund
malinois	Hund,Haustier,Schäferhund
briard	Hund,Haustier
kelpie	Hund,Haustier
komondor	Hund,Haustier
Old English sheepdog	Hund,Haustier
Shetland sheepdog	Hund,Haustier,Sheltie
collie	Hund,Haustier,Collie
Border collie	Hund,Haustier,Border Collie
Bouvier des Flandres	Hund,Haustier
Rottweiler	Hund,Haustier,Rottweiler
German shepherd	Hund,Haustier,Schäferhund
Doberman	Hund,Haustier,Dobermann
miniature pinscher	Hund,Haustier,Zwergpinscher
Greater Swiss Mountain dog	Hund,Haustier,Sennenhund
Bernese mountain dog	Hund,Haustier,Berner Sennenhund
Appenzeller	Hund,Haustier,Sennenhund
EntleBucher	Hund,Haustier,Sennenhund
boxer	Hund,Haustier,Boxer
bull mastiff	Hund,Haustier,Mastiff
Tibetan mastiff	Hund,Haustier
French bulldog	Hund,Haustier,Französische Bulldogge
Great Dane	Hund,Haustier,Dogge
Saint Bernard	Hund,Haustier,Bernhardiner
Eskimo dog	Hund,Haustier,Husky
malamute	Hund,Haustier,Husky
Siberian husky	Hund,Haustier,Husky
dalmatian	Hund,Haustier,Dalmatiner
affenpinscher	Hund,Haustier
basenji	Hund,Haustier
pug	Hund,Haustier,Mops
Leonberg	Hund,Haustier,Leonberger
Newfoundland	Hund,Haustier,Neufundländer
Great Pyrenees	Hund,Haustier
Samoyed	Hund,Haustier,Samojede
Pomeranian	Hund,Haustier,Zwergspitz
chow	Hund,Haustier,Chow-Chow
keeshond	Hund,Haustier,Spitz
Brabancon griffon	Hund,Haustier
Pembroke	Hund,Haustier,Corgi
Cardigan	Hund,Haustier,Corgi
toy poodle	Hund,Haustier,Pudel
miniature poodle	Hund,Haustier,Pudel
standard poodle	Hund,Haustier,Pudel
Mexican hairless	Hund,Haustier
timber wolf	Wolf
white wolf	Wolf
red wolf	Wolf
coyote	Kojote
dingo	Wildhund
dhole	Wildhund
African hunting dog	Wildhund
hyena	Hyäne
red fox	Fuchs
kit fox	Fuchs
Arctic fox	Fuchs
grey fox	Fuchs
tabby	Katze,Haustier
tiger cat	Katze,Haustier
Persian cat	Katze,Haustier,Perserkatze
Siamese cat	Katze,Haustier,Siamkatze
Egyptian cat	Katze,Haustier
cougar	Raubkatze,Puma
lynx	Raubkatze,Luchs
leopard	Raubkatze,Leopard
snow leopard	Raubkatze,Schneeleopard
jaguar	Raubkatze,Jaguar
lion	Raubkatze,Löwe
tiger	Raubkatze,Tiger
cheetah	Raubkatze,Gepard
brown bear	Bär
American black bear	Bär
ice bear	Bär,Eisbär
sloth bear	Bär
mongoose	Mungo
meerkat	Erdmännchen
tiger beetle	Insekt,Käfer
ladybug	Insekt,Käfer,Marienkäfer
ground beetle	Insekt,Käfer
long-horned beetle	Insekt,Käfer
leaf beetle	Insekt,Käfer
dung beetle	Insekt,Käfer
rhinoceros beetle	Insekt,Käfer
weevil	Insekt,Käfer
fly	Insekt,Fliege
bee	Insekt,Biene
ant	Insekt,Ameise
grasshopper	Insekt,Heuschrecke
cricket	Insekt,Heuschrecke
walking stick	Insekt,Stabschrecke
cockroach	Insekt,Kakerlake
mantis	Insekt,Gottesanbeterin
cicada	Insekt,Zikade
leafhopper	Insekt
lacewing	Insekt
dragonfly	Insekt,Libelle
damselfly	Insekt,Libelle
admiral	Insekt,Schmetterling
ringlet	Insekt,Schmetterling
monarch	Insekt,Schmetterling
cabbage butterfly	Insekt,Schmetterling
sulphur butterfly	Insekt,Schmetterling
lycaenid	Insekt,Schmetterling
starfish	Seestern,Meerestier
sea urchin	Seeigel,Meerestier
sea cucumber	Seegurke,Meerestier
wood rabbit	Hase,Kaninchen
hare	Hase,Kaninchen
Angora	Hase,Kaninchen
hamster	Hamster,Haustier
porcupine	Stachelschwein
fox squirrel	Eichhörnchen
marmot	Murmeltier
beaver	Biber
guinea pig	Meerschweinchen,Haustier
sorrel	Pferd
zebra	Zebra
hog	Schwein
wild boar	Wildschwein
warthog	Warzenschwein
hippopotamus	Nilpferd
ox	Rind,Kuh
water buffalo	Büffel,Rind
bison	Bison,Rind
ram	Schaf
bighorn	Schaf
ibex	Steinbock,Ziege
hartebeest	Antilope
impala	Antilope
gazelle	Antilope,Gazelle
Arabian camel	Kamel
llama	Lama
weasel	Marder
mink	Marder
polecat	Marder
black-footed ferret	Marder,Frettchen
otter	Otter
skunk	Stinktier
badger	Dachs
armadillo	Gürteltier
three-toed sloth	Faultier
orangutan	Affe,Orang-Utan
gorilla	Affe,Gorilla
chimpanzee	Affe,Schimpanse
gibbon	Affe
siamang	Affe
guenon	Affe
patas	Affe
baboon	Affe,Pavian
macaque	Affe
langur	Affe
colobus	Affe
proboscis monkey	Affe
marmoset	Affe
capuchin	Affe
howler monkey	Affe
titi	Affe
spider monkey	Affe
squirrel monkey	Affe
Madagascar cat	Affe,Lemur
indri	Affe,Lemur
Indian elephant	Elefant
African elephant	Elefant
lesser panda	Roter Panda
giant panda	Panda
barracouta	Fisch
eel	Fisch,Aal
coho	Fisch,Lachs
rock beauty	Fisch
anemone fish	Fisch,Clownfisch
sturgeon	Fisch
gar	Fisch
lionfish	Fisch,Feuerfisch
puffer	Fisch,Kugelfisch
abacus	Abakus
abaya	Kleid
academic gown	Talar
accordion	Akkordeon,Instrument
acoustic guitar	Gitarre,Instrument
aircraft carrier	Schiff,Flugzeugträger
airliner	Flugzeug
airship	Luftschiff
altar	Altar,Kirche
ambulance	Krankenwagen,Auto,Fahrzeug
amphibian	Amphibienfahrzeug,Fahrzeug
analog clock	Uhr
apiary	Bienenstock
apron	Schürze
ashcan	Mülleimer
assault rifle	Gewehr
backpack	Rucksack,Tasche
bakery	Bäckerei,Geschäft
balance beam	Turnen,Sport
balloon	Luftballon
ballpoint	Kugelschreiber,Stift
Band Aid	Pflaster
banjo	Banjo,Instrument
bannister	Geländer,Treppe
barbell	Hantel,Sport
barber chair	Friseurstuhl,Friseur
barbershop	Friseur,Geschäft
barn	Scheune,Bauernhof
barometer	Barometer
barrel	Fass
barrow	Schubkarre
baseball	Baseball,Sport,Ball
basketball	Basketball,Sport,Ball
bassinet	Babybett,Baby
bassoon	Fagott,Instrument
bathing cap	Badekappe
bath towel	Handtuch
bathtub	Badewanne,Bad
beach wagon	Kombi,Auto,Fahrzeug
beacon	Leuchtturm
beaker	Becherglas
bearskin	Bärenfellmütze
beer bottle	Bier,Flasche,Getränk
beer glass	Bier,Glas,Getränk
bell cote	Kirchturm,Kirche
bib	Lätzchen,Baby
bicycle-built-for-two	Tandem,Fahrrad
bikini	Bikini,Strand
binder	Ordner
binoculars	Fernglas
birdhouse	Vogelhaus
boathouse	Bootshaus,See
bobsled	Bob,Wintersport,Sport
bolo tie	Krawatte
bonnet	Haube
bookcase	Bücherregal,Regal,Buch
bookshop	Buchhandlung,Buch,Geschäft
bottlecap	Kronkorken
bow	Bogen
bow tie	Fliege (Krawatte)
brass	Messing
brassiere	BH
breakwater	Wellenbrecher,Meer
breastplate	Rüstung
broom	Besen
bucket	Eimer
buckle	Gürtelschnalle
bulletproof vest	Schutzweste
bullet train	Zug,Schnellzug
butcher shop	Metzgerei,Geschäft
cab	Taxi,Auto,Fahrzeug
caldron	Kessel
candle	Kerze
cannon	Kanone
canoe	Kanu,Boot
can opener	Dosenöffner
cardigan	Strickjacke,Jacke
car mirror	Autospiegel,Auto
carousel	Karussell,Jahrmarkt
carpenters kit	Werkzeug
carton	Karton
car wheel	Rad,Reifen,Auto
cash machine	Geldautomat
cassette	Kassette
cassette player	Kassettenrekorder
castle	Burg,Schloss
catamaran	Katamaran,Boot
CD player	CD-Spieler
cello	Cello,Instrument
cellular telephone	Handy
chain	Kette
chainlink fence	Zaun
chain mail	Kettenhemd
chain saw	Kettensäge,Werkzeug
chest	Truhe
chiffonier	Kommode
chime	Windspiel
china cabinet	Vitrine,Schrank
Christmas stocking	Weihnachten,Nikolausstiefel
church	Kirche
cinema	Kino
cleaver	Hackbeil,Messer
cliff dwelling	Felsenwohnung,Ruine
cloak	Umhang
clog	Holzschuh,Schuh
cocktail shaker	Cocktail,Getränk
coffee mug	Tasse,Kaffee
coffeepot	Kaffeekanne,Kaffee
coil	Spirale
combination lock	Schloss (Zahlenschloss)
computer keyboard	Tastatur,Computer
confectionery	Süßwaren,Geschäft
container ship	Containerschiff,Schiff
convertible	Cabrio,Auto,Fahrzeug
corkscrew	Korkenzieher
cornet	Kornett,Instrument
cowboy boot	Cowboystiefel,Schuh
cowboy hat	Cowboyhut,Hut
cradle	Wiege,Baby
crane	Kran,Baustelle
crash helmet	Helm,Motorrad
crate	Kiste
crib	Babybett,Baby
Crock Pot	Kochtopf
croquet ball	Krocket,Ball
crutch	Krücke
cuirass	Rüstung
dam	Staudamm
desk	Schreibtisch
desktop computer	Computer
dial telephone	Telefon
diaper	Windel,Baby
digital clock	Uhr,Digitaluhr
digital watch	Armbanduhr,Uhr
dining table	Tisch,Esstisch
dishrag	Spüllappen
dishwasher	Spülmaschine,Küche
disk brake	Bremse,Auto
dock	Hafen,Schiff
dogsled	Hundeschlitten,Schlitten,Schnee
dome	Kuppel
doormat	Fußmatte
drilling platform	Bohrinsel,Meer
drum	Trommel,Instrument
drumstick	Trommelstock
dumbbell	Hantel,Sport
Dutch oven	Kochtopf
electric fan	Ventilator
electric guitar	E-Gitarre,Gitarre,Instrument
electric locomotive	Lokomotive,Zug
entertainment center	Fernseher,Wohnzimmer
envelope	Briefumschlag,Brief
espresso maker	Espressomaschine,Kaffee
face powder	Puder,Schminke
feather boa	Federboa
file	Aktenschrank
fireboat	Feuerlöschboot,Boot
fire engine	Feuerwehr,Fahrzeug
fire screen	Kaminschirm,Kamin
flagpole	Fahnenmast,Fahne
flute	Flöte,Instrument
folding chair	Klappstuhl,Stuhl
football helmet	Footballhelm,Sport
forklift	Gabelstapler,Fahrzeug
fountain	Brunnen
fountain pen	Füller,Stift
four-poster	Himmelbett,Bett
freight car	Güterwagen,Zug
French horn	Horn,Instrument
frying pan	Pfanne,Küche
fur coat	Pelzmantel,Mantel
garbage truck	Müllwagen,Lastwagen,Fahrzeug
gasmask	Gasmaske
gas pump	Tankstelle
goblet	Kelch,Glas
go-kart	Kart,Fahrzeug
golf ball	Golf,Sport,Ball
golfcart	Golfwagen,Golf
gondola	Gondel,Venedig,Boot
gong	Gong
gown	Kleid,Abendkleid
grand piano	Klavier,Instrument
greenhouse	Gewächshaus,Garten
grille	Kühlergrill,Auto
grocery store	Supermarkt,Geschäft
guillotine	Guillotine
hair slide	Haarspange
hair spray	Haarspray
half track	Panzer
hammer	Hammer,Werkzeug
hamper	Wäschekorb,Korb
hand blower	Föhn
hand-held computer	Handy,PDA
handkerchief	Taschentuch
hard disc	Festplatte,Computer
harmonica	Mundharmonika,Instrument
harp	Harfe,Instrument
harvester	Mähdrescher,Landwirtschaft,Fahrzeug
hatchet	Beil,Werkzeug
holster	Holster
home theater	Heimkino,Fernseher
honeycomb	Waben,Honig
hook	Haken
hoopskirt	Reifrock,Kleid
horizontal bar	Reck,Turnen,Sport
horse cart	Pferdekutsche,Pferd
hourglass	Sanduhr,Uhr
iPod	MP3-Spieler
iron	Bügeleisen
jack-o-lantern	Halloween,Kürbis
jean	Jeans
jeep	Jeep,Geländewagen,Auto,Fahrzeug
jersey	Trikot,T-Shirt
jigsaw puzzle	Puzzle,Spiel
jinrikisha	Rikscha
joystick	Joystick,Spiel
kimono	Kimono
knee pad	Knieschoner
knot	Knoten,Seil
lab coat	Laborkittel
ladle	Schöpfkelle,Küche
lampshade	Lampe
laptop	Laptop,Computer
lawn mower	Rasenmäher,Garten
lens cap	Objektivdeckel,Kamera
letter opener	Brieföffner
library	Bibliothek,Buch
lifeboat	Rettungsboot,Boot
lighter	Feuerzeug
limousine	Limousine,Auto,Fahrzeug
liner	Kreuzfahrtschiff,Schiff
lipstick	Lippenstift,Schminke
Loafer	Halbschuh,Schuh
lotion	Lotion,Creme
loudspeaker	Lautsprecher
loupe	Lupe
lumbermill	Sägewerk
magnetic compass	Kompass
mailbag	Posttasche,Tasche
mailbox	Briefkasten
maillot	Badeanzug,Strand
maillot	Badeanzug,Strand
manhole cover	Gullydeckel,Straße
maraca	Rassel,Instrument
marimba	Marimba,Instrument
mask	Maske
matchstick	Streichholz
maypole	Maibaum
maze	Labyrinth
measuring cup	Messbecher,Küche
medicine chest	Arzneischrank,Bad
megalith	Megalith,Stein
microphone	Mikrofon
microwave	Mikrowelle,Küche
military uniform	Uniform
milk can	Milchkanne
minibus	Kleinbus,Bus,Fahrzeug
miniskirt	Minirock,Rock
minivan	Van,Auto,Fahrzeug
missile	Rakete
mitten	Handschuh
mixing bowl	Schüssel,Küche
mobile home	Wohnmobil,Camping,Fahrzeug
Model T	Oldtimer,Auto,Fahrzeug
modem	Router
monastery	Kloster,Kirche
monitor	Bildschirm,Computer
moped	Mofa,Roller,Fahrzeug
mortar	Mörser
mortarboard	Doktorhut,Abschluss
mosque	Moschee
mosquito net	Moskitonetz
motor scooter	Roller,Motorroller,Fahrzeug
mountain bike	Mountainbike,Fahrrad
mountain tent	Zelt,Camping
mouse	Computermaus,Computer
mousetrap	Mausefalle
moving van	Umzugswagen,Lastwagen,Fahrzeug
muzzle	Maulkorb,Hund
nail	Nagel,Werkzeug
neck brace	Halskrause
necklace	Halskette,Schmuck
nipple	Babyflasche,Baby
notebook	Notebook,Laptop,Computer
obelisk	Obelisk,Denkmal
oboe	Oboe,Instrument
ocarina	Okarina,Instrument
odometer	Tacho,Auto
oil filter	Ölfilter
organ	Orgel,Instrument,Kirche
oscilloscope	Oszilloskop
overskirt	Rock
oxcart	Ochsenkarren
oxygen mask	Sauerstoffmaske
packet	Verpackung
paddle	Paddel,Boot
paddlewheel	Schaufelrad
padlock	Vorhängeschloss
paintbrush	Pinsel
pajama	Schlafanzug
palace	Palast,Schloss
panpipe	Panflöte,Instrument
paper towel	Küchenrolle
parachute	Fallschirm
parallel bars	Barren,Turnen,Sport
park bench	Parkbank,Bank,Park
parking meter	Parkuhr,Straße
passenger car	Personenwagen,Zug
patio	Terrasse
pay-phone	Telefonzelle,Telefon
pedestal	Sockel
pencil box	Federmäppchen,Schule
pencil sharpener	Anspitzer,Schule
perfume	Parfüm
Petri dish	Petrischale,Labor
photocopier	Kopierer,Büro
pick	Plektrum,Gitarre
pickelhaube	Pickelhaube,Helm
picket fence	Gartenzaun,Zaun
pickup	Pick-up,Auto,Fahrzeug
pier	Steg,See
piggy bank	Sparschwein
pill bottle	Tablettendose,Medikament
pillow	Kissen
ping-pong ball	Tischtennis,Sport,Ball
pinwheel	Windrad
pirate	Piratenschiff,Schiff
pitcher	Krug
plane	Hobel,Werkzeug
planetarium	Planetarium
plastic bag	Plastiktüte,Tüte
plate rack	Abtropfgestell,Küche
plow	Pflug,Landwirtschaft
plunger	Pümpel
Polaroid camera	Polaroid,Kamera
pole	Mast
police van	Polizei,Fahrzeug
poncho	Poncho
pool table	Billard,Spiel
pop bottle	Flasche,Getränk
pot	Topfpflanze,Pflanze
potters wheel	Töpferscheibe
power drill	Bohrmaschine,Werkzeug
prayer rug	Gebetsteppich,Teppich
printer	Drucker,Büro
prison	Gefängnis
projectile	Geschoss
projector	Beamer
puck	Puck,Eishockey,Sport
punching bag	Boxsack,Sport
purse	Handtasche,Tasche
quill	Feder
quilt	Steppdecke,Decke
racer	Rennwagen,Auto,Fahrzeug
racket	Tennisschläger,Tennis,Sport
radiator	Heizkörper
radio	Radio
radio telescope	Radioteleskop
rain barrel	Regentonne
recreational vehicle	Wohnmobil,Camping,Fahrzeug
reel	Angelrolle,Angeln
reflex camera	Kamera,Spiegelreflexkamera
refrigerator	Kühlschrank,Küche
remote control	Fernbedienung
restaurant	Restaurant
revolver	Revolver
rifle	Gewehr
rocking chair	Schaukelstuhl,Stuhl
rotisserie	Grill
rubber eraser	Radiergummi,Schule
rugby ball	Rugby,Sport,Ball
rule	Lineal,Schule
running shoe	Turnschuh,Schuh
safe	Tresor
safety pin	Sicherheitsnadel
saltshaker	Salzstreuer,Küche
sandal	Sandale,Schuh
sarong	Sarong
sax	Saxofon,Instrument
scabbard	Scheide
scale	Waage
school bus	Schulbus,Bus,Fahrzeug
schooner	Segelschiff,Schiff,Boot
scoreboard	Anzeigetafel,Stadion,Sport
screen	Bildschirm
screw	Schraube,Werkzeug
screwdriver	Schraubenzieher,Werkzeug
seat belt	Sicherheitsgurt,Auto
sewing machine	Nähmaschine
shield	Schild
shoe shop	Schuhgeschäft,Schuh,Geschäft
shoji	Schiebetür
shopping basket	Einkaufskorb,Einkaufen
shopping cart	Einkaufswagen,Einkaufen
shovel	Schaufel,Werkzeug
shower cap	Duschhaube,Bad
shower curtain	Duschvorhang,Bad,Vorhang
ski	Ski,Skifahren,Schnee,Wintersport
ski mask	Sturmhaube
sleeping bag	Schlafsack,Camping
slide rule	Rechenschieber
sliding door	Schiebetür
slot	Spielautomat
snorkel	Schnorchel,Tauchen
snowmobile	Schneemobil,Schnee,Fahrzeug
snowplow	Schneepflug,Schnee,Fahrzeug
soap dispenser	Seifenspender,Bad
soccer ball	Fußball,Sport,Ball
sock	Socke
solar dish	Solaranlage
sombrero	Sombrero,Hut
soup bowl	Suppe,Schüssel,Essen
space bar	Tastatur,Computer
space heater	Heizlüfter
space shuttle	Spaceshuttle,Raumfahrt
spatula	Pfannenwender,Küche
speedboat	Motorboot,Boot
spider web	Spinnennetz
spindle	Spindel
sports car	Sportwagen,Auto,Fahrzeug
spotlight	Scheinwerfer
stage	Bühne,Konzert
steam locomotive	Dampflok,Zug
steel arch bridge	Brücke
steel drum	Steeldrum,Instrument
stethoscope	Stethoskop,Arzt
stole	Stola
stone wall	Mauer,Steinmauer
stopwatch	Stoppuhr,Uhr
stove	Herd,Küche
strainer	Sieb,Küche
streetcar	Straßenbahn,Fahrzeug
stretcher	Trage
studio couch	Sofa
stupa	Stupa,Tempel
submarine	U-Boot
suit	Anzug
sundial	Sonnenuhr,Uhr
sunglass	Sonnenbrille,Brille
sunglasses	Sonnenbrille,Brille
sunscreen	Sonnencreme,Strand
suspension bridge	Hängebrücke,Brücke
swab	Wattestäbchen
sweatshirt	Pullover,Pulli
swimming trunks	Badehose,Strand
swing	Schaukel,Spielplatz
switch	Schalter
syringe	Spritze,Medikament
table lamp	Tischlampe,Lampe
tank	Panzer
tape player	Tonbandgerät
teapot	Teekanne,Tee
teddy	Teddy,Spielzeug
television	Fernseher
tennis ball	Tennis,Sport,Ball
thatch	Strohdach,Haus
theater curtain	Theater,Vorhang,Bühne
thimble	Fingerhut
thresher	Dreschmaschine,Landwirtschaft
throne	Thron
tile roof	Dach,Haus
toaster	Toaster,Küche
tobacco shop	Tabakladen,Geschäft
toilet seat	Toilette,Bad
torch	Fackel
totem pole	Totempfahl
tow truck	Abschleppwagen,Lastwagen,Fahrzeug
toyshop	Spielzeugladen,Spielzeug,Geschäft
tractor	Traktor,Landwirtschaft,Fahrzeug
trailer truck	Lastwagen,Lkw,Fahrzeug
tray	Tablett
trench coat	Trenchcoat,Mantel
tricycle	Dreirad,Fahrrad
trimaran	Trimaran,Boot
tripod	Stativ,Kamera
triumphal arch	Triumphbogen,Denkmal
trolleybus	Oberleitungsbus,Bus,Fahrzeug
trombone	Posaune,Instrument
tub	Wanne
turnstile	Drehkreuz
typewriter keyboard	Schreibmaschine
umbrella	Regenschirm,Schirm
unicycle	Einrad
upright	Klavier,Instrument
vacuum	Staubsauger
vase	Vase,Blume
vault	Gewölbe
velvet	Samt,Stoff
vending machine	Automat
vestment	Messgewand,Kirche
viaduct	Viadukt,Brücke
violin	Geige,Instrument
volleyball	Volleyball,Sport,Ball
waffle iron	Waffeleisen,Küche
wall clock	Wanduhr,Uhr
wallet	Geldbörse
wardrobe	Kleiderschrank,Schrank
warplane	Kampfflugzeug,Flugzeug
washbasin	Waschbecken,Bad
washer	Waschmaschine
water bottle	Trinkflasche,Flasche
water jug	Wasserkrug,Krug
water tower	Wasserturm,Turm
whiskey jug	Krug
whistle	Pfeife
wig	Perücke
window screen	Fliegengitter,Fenster
window shade	Rollo,Fenster
Windsor tie	Krawatte
wine bottle	Wein,Flasche,Getränk
wing	Flugzeug,Flügel
wok	Wok,Küche
wooden spoon	Kochlöffel,Küche
wool	Wolle
worm fence	Zaun
wreck	Wrack,Schiff
yawl	Segelboot,Boot
yurt	Jurte,Zelt
web site	Webseite,Bildschirmfoto
comic book	Comic,Buch
crossword puzzle	Kreuzworträtsel,Zeitung
street sign	Straßenschild,Schild,Straße
traffic light	Ampel,Straße
book jacket	Buch
menu	Speisekarte,Restaurant
plate	Teller,Essen
guacamole	Guacamole,Essen
consomme	Suppe,Essen
hot pot	Feuertopf,Essen
trifle	Nachtisch,Essen
ice cream	Eis,Nachtisch,Essen
ice lolly	Eis,Eis am Stiel,Nachtisch
French loaf	Brot,Baguette,Essen
bagel	Bagel,Brot,Essen
pretzel	Brezel,Essen
cheeseburger	Burger,Essen
hotdog	Hotdog,Essen
mashed potato	Kartoffelbrei,Essen
head cabbage	Kohl,Gemüse,Essen
broccoli	Brokkoli,Gemüse,Essen
cauliflower	Blumenkohl,Gemüse,Essen
zucchini	Zucchini,Gemüse,Essen
spaghetti squash	Kürbis,Gemüse,Essen
acorn squash	Kürbis,Gemüse,Essen
butternut squash	Kürbis,Gemüse,Essen
cucumber	Gurke,Gemüse,Essen
artichoke	Artischocke,Gemüse,Essen
bell pepper	Paprika,Gemüse,Essen
cardoon	Gemüse,Essen
mushroom	Pilz
Granny Smith	Apfel,Obst,Essen
strawberry	Erdbeere,Obst,Essen
orange	Orange,Obst,Essen
lemon	Zitrone,Obst,Essen
fig	Feige,Obst,Essen
pineapple	Ananas,Obst,Essen
banana	Banane,Obst,Essen
jackfruit	Jackfrucht,Obst,Essen
custard apple	Obst,Essen
pomegranate	Granatapfel,Obst,Essen
hay	Heu,Landwirtschaft
carbonara	Nudeln,Pasta,Essen
chocolate sauce	Schokolade,Nachtisch,Essen
dough	Teig,Backen
meat loaf	Hackbraten,Fleisch,Essen
pizza	Pizza,Essen
potpie	Pastete,Essen
burrito	Burrito,Essen
red wine	Wein,Rotwein,Getränk
espresso	Kaffee,Espresso,Getränk
cup	Tasse
eggnog	Eierlikör,Getränk
alp	Berg,Alpen
bubble	Seifenblase
cliff	Klippe,Felsen
coral reef	Korallenriff,Meer,Tauchen
geyser	Geysir
lakeside	See,Ufer
promontory	Küste,Meer
sandbar	Sandbank,Strand
seashore	Strand,Meer,Küste
valley	Tal,Berg
volcano	Vulkan,Berg
ballplayer	Person,Baseball,Sport
groom	Person,Bräutigam,Hochzeit
scuba diver	Person,Tauchen
rapeseed	Raps,Feld,Blume
daisy	Gänseblümchen,Blume
yellow ladys slipper	Orchidee,Blume
corn	Mais,Feld
acorn	Eichel
hip	Hagebutte
buckeye	Kastanie
coral fungus	Pilz
agaric	Pilz
gyromitra	Pilz
stinkhorn	Pilz
earthstar	Pilz
hen-of-the-woods	Pilz
bolete	Pilz
ear	Maiskolben,Mais,Gemüse
toilet tissue	Toilettenpapier,Bad
""".trim('\n')

    /** German words per class index */
    val words: List<List<String>> by lazy { parse(TABLE) }

    /** All words that name animals (for the „Tiere“ group). */
    val animals: Set<String> by lazy { words.take(LAST_ANIMAL + 1).flatten().toSet() }

    fun parse(table: String): List<List<String>> = table.lines().filter { it.isNotBlank() }.map { l ->
        l.substringAfter('\t', "").split(',').map { it.trim() }.filter { it.isNotEmpty() }
    }

    /** Softmax of the model's raw outputs. */
    fun softmax(logits: FloatArray): FloatArray {
        if (logits.isEmpty()) return logits
        val max = logits.max()
        val e = FloatArray(logits.size) { i -> kotlin.math.exp((logits[i] - max).toDouble()).toFloat() }
        val s = e.sum()
        for (i in e.indices) e[i] /= s
        return e
    }

    /** The photo's words with their summed probability, best first, those from [MIN], at most [MAX]. */
    fun labels(probs: FloatArray, table: List<List<String>> = words, min: Float = MIN, max: Int = MAX): List<Pair<String, Float>> {
        val sum = HashMap<String, Float>()
        val n = minOf(probs.size, table.size)
        for (i in 0 until n) {
            val p = probs[i]
            if (p < 0.005f) continue
            table[i].forEach { w -> sum[w] = (sum[w] ?: 0f) + p }
        }
        return sum.entries.filter { it.value >= min }.sortedByDescending { it.value }.take(max).map { it.key to it.value.coerceAtMost(1f) }
    }
}
