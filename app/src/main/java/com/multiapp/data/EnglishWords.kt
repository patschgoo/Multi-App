package com.multiapp.data

/** English names for the two long word lists that stay German in the code: cities of the world clock and things in photos (long-run 7B). */
object EnglishWords {
    private fun pairs(raw: String) = raw.split('|', '\n').map { it.trim() }.filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=') }

    private val cities by lazy { pairs("""
        Addis Abeba=Addis Ababa|Algier=Algiers|Athen=Athens|Bagdad=Baghdad|Peking=Beijing|Belgrad=Belgrade|Brüssel=Brussels|Bukarest=Bucharest|Kairo=Cairo
        Kapstadt=Cape Town|Damaskus=Damascus|Daressalam=Dar es Salaam|Genf=Geneva|Guatemala-Stadt=Guatemala City|Havanna=Havana
        Ho-Chi-Minh-Stadt=Ho Chi Minh City|Hongkong=Hong Kong|Karatschi=Karachi|Khartum=Khartoum|Kiew=Kyiv|Köln=Cologne|Kopenhagen=Copenhagen|Lissabon=Lisbon
        Luxemburg=Luxembourg|Marrakesch=Marrakesh|Mekka=Mecca|Mexiko-Stadt=Mexico City|Mailand=Milan|Moskau=Moscow|München=Munich|Nizza=Nice
        Panama-Stadt=Panama City|Prag=Prague|Riad=Riyadh|Rom=Rome|Singapur=Singapore|Taipeh=Taipei|Taschkent=Tashkent|Tiflis=Tbilisi|Teheran=Tehran
        Teneriffa=Tenerife|Tokio=Tokyo|Ulan Bator=Ulaanbaatar|Warschau=Warsaw|Wien=Vienna|Windhuk=Windhoek|Eriwan=Yerevan|Zürich=Zurich""") }
    private val citiesBack by lazy { cities.entries.associate { (d, e) -> e to d } }

    /** A place's name in the app's language, also one that was saved in the other language. */
    fun city(name: String): String = (if (Tr.en) cities[name] else citiesBack[name]) ?: name

    private val photo by lazy { pairs("""
        Fisch=Fish|Goldfisch=Goldfish|Hai=Shark|Rochen=Ray|Vogel=Bird|Huhn=Chicken|Strauß=Ostrich|Rotkehlchen=Robin|Elster=Magpie|Greifvogel=Bird of prey
        Adler=Eagle|Eule=Owl|Amphibie=Amphibian|Frosch=Frog|Schildkröte=Turtle|Reptil=Reptile|Eidechse=Lizard|Leguan=Iguana|Chamäleon=Chameleon
        Krokodil=Crocodile|Dinosaurier=Dinosaur|Schlange=Snake|Spinne=Spider|Skorpion=Scorpion|Zecke=Tick|Insekt=Insect|Tausendfüßer=Millipede|Pfau=Peacock
        Papagei=Parrot|Kolibri=Hummingbird|Tukan=Toucan|Ente=Duck|Gans=Goose|Schwan=Swan|Elefant=Elephant|Ameisenigel=Echidna|Schnabeltier=Platypus
        Känguru=Kangaroo|Qualle=Jellyfish|Seeanemone=Sea anemone|Koralle=Coral|Wurm=Worm|Muschel=Shell|Schnecke=Snail|Meeresschnecke=Sea slug
        Meerestier=Sea animal|Krebs=Crustacean|Krabbe=Crab|Hummer=Lobster|Assel=Woodlouse|Storch=Stork|Reiher=Heron|Kranich=Crane (bird)|Pelikan=Pelican
        Pinguin=Penguin|Möwe=Seagull|Wal=Whale|Seekuh=Manatee|Robbe=Seal|Seelöwe=Sea lion|Hund=Dog|Haustier=Pet|Malteser=Maltese|Barsoi=Borzoi
        Windhund=Greyhound|Vorstehhund=Pointer|Schäferhund=Shepherd dog|Dobermann=Doberman|Zwergpinscher=Miniature Pinscher|Sennenhund=Mountain dog
        Berner Sennenhund=Bernese Mountain Dog|Französische Bulldogge=French Bulldog|Dogge=Great Dane|Bernhardiner=Saint Bernard|Dalmatiner=Dalmatian|Mops=Pug
        Neufundländer=Newfoundland|Samojede=Samoyed|Zwergspitz=Pomeranian|Chow-Chow=Chow Chow|Pudel=Poodle|Kojote=Coyote|Wildhund=Wild dog|Hyäne=Hyena
        Fuchs=Fox|Katze=Cat|Perserkatze=Persian cat|Siamkatze=Siamese cat|Raubkatze=Big cat|Puma=Cougar|Luchs=Lynx|Schneeleopard=Snow leopard|Löwe=Lion
        Gepard=Cheetah|Bär=Bear|Eisbär=Polar bear|Mungo=Mongoose|Erdmännchen=Meerkat|Käfer=Beetle|Marienkäfer=Ladybug|Fliege=Fly|Biene=Bee|Ameise=Ant
        Heuschrecke=Grasshopper|Stabschrecke=Stick insect|Kakerlake=Cockroach|Gottesanbeterin=Mantis|Zikade=Cicada|Libelle=Dragonfly|Schmetterling=Butterfly
        Seestern=Starfish|Seeigel=Sea urchin|Seegurke=Sea cucumber|Hase=Hare|Kaninchen=Rabbit|Stachelschwein=Porcupine|Eichhörnchen=Squirrel|Murmeltier=Marmot
        Biber=Beaver|Meerschweinchen=Guinea pig|Pferd=Horse|Schwein=Pig|Wildschwein=Wild boar|Warzenschwein=Warthog|Nilpferd=Hippo|Rind=Cattle|Kuh=Cow
        Büffel=Buffalo|Schaf=Sheep|Steinbock=Ibex|Ziege=Goat|Antilope=Antelope|Kamel=Camel|Lama=Llama|Marder=Marten|Frettchen=Ferret|Stinktier=Skunk
        Dachs=Badger|Gürteltier=Armadillo|Faultier=Sloth|Affe=Monkey|Orang-Utan=Orangutan|Schimpanse=Chimpanzee|Pavian=Baboon|Roter Panda=Red panda|Aal=Eel
        Lachs=Salmon|Clownfisch=Clownfish|Feuerfisch=Lionfish|Kugelfisch=Pufferfish|Abakus=Abacus|Kleid=Dress|Talar=Gown|Akkordeon=Accordion|Gitarre=Guitar
        Schiff=Ship|Flugzeugträger=Aircraft carrier|Flugzeug=Airplane|Luftschiff=Airship|Kirche=Church|Krankenwagen=Ambulance|Auto=Car|Fahrzeug=Vehicle
        Amphibienfahrzeug=Amphibious vehicle|Uhr=Clock|Bienenstock=Beehive|Schürze=Apron|Mülleimer=Trash can|Gewehr=Rifle|Rucksack=Backpack|Tasche=Bag
        Bäckerei=Bakery|Geschäft=Shop|Turnen=Gymnastics|Sport=Sports|Luftballon=Balloon|Kugelschreiber=Ballpoint pen|Stift=Pen|Pflaster=Band-aid
        Geländer=Railing|Treppe=Stairs|Hantel=Dumbbell|Friseurstuhl=Barber chair|Friseur=Barber|Scheune=Barn|Bauernhof=Farm|Fass=Barrel|Schubkarre=Wheelbarrow
        Babybett=Crib|Fagott=Bassoon|Badekappe=Swimming cap|Handtuch=Towel|Badewanne=Bathtub|Bad=Bathroom|Kombi=Station wagon|Leuchtturm=Lighthouse
        Becherglas=Beaker|Bärenfellmütze=Bearskin hat|Bier=Beer|Flasche=Bottle|Getränk=Drink|Glas=Glass|Kirchturm=Church tower|Lätzchen=Bib|Fahrrad=Bicycle
        Strand=Beach|Ordner=Binder|Fernglas=Binoculars|Vogelhaus=Birdhouse|Bootshaus=Boathouse|See=Lake|Bob=Bobsled|Wintersport=Winter sports|Krawatte=Tie
        Haube=Bonnet|Bücherregal=Bookcase|Regal=Shelf|Buch=Book|Buchhandlung=Bookstore|Kronkorken=Bottle cap|Bogen=Bow|Fliege (Krawatte)=Bow tie|Messing=Brass
        BH=Bra|Wellenbrecher=Breakwater|Meer=Sea|Rüstung=Armor|Besen=Broom|Eimer=Bucket|Gürtelschnalle=Belt buckle|Schutzweste=Protective vest|Zug=Train
        Schnellzug=Express train|Metzgerei=Butcher shop|Kessel=Kettle|Kerze=Candle|Kanone=Cannon|Kanu=Canoe|Boot=Boat|Dosenöffner=Can opener
        Strickjacke=Cardigan|Jacke=Jacket|Autospiegel=Car mirror|Karussell=Carousel|Jahrmarkt=Fair|Werkzeug=Tool|Karton=Cardboard box|Rad=Wheel|Reifen=Tire
        Geldautomat=ATM|Kassette=Cassette|Kassettenrekorder=Cassette player|Burg=Castle|Schloss=Château|Katamaran=Catamaran|CD-Spieler=CD player|Handy=Phone
        Kette=Chain|Zaun=Fence|Kettenhemd=Chain mail|Kettensäge=Chainsaw|Truhe=Chest|Kommode=Dresser|Windspiel=Wind chime|Vitrine=Display cabinet
        Schrank=Cabinet|Weihnachten=Christmas|Nikolausstiefel=Christmas stocking|Kino=Cinema|Hackbeil=Cleaver|Messer=Knife|Felsenwohnung=Cliff dwelling
        Ruine=Ruin|Umhang=Cloak|Holzschuh=Clog|Schuh=Shoe|Tasse=Cup|Kaffee=Coffee|Kaffeekanne=Coffee pot|Spirale=Spiral
        Schloss (Zahlenschloss)=Combination lock|Tastatur=Keyboard|Süßwaren=Sweets|Containerschiff=Container ship|Cabrio=Convertible|Korkenzieher=Corkscrew
        Kornett=Cornet|Cowboystiefel=Cowboy boot|Cowboyhut=Cowboy hat|Hut=Hat|Wiege=Cradle|Kran=Crane|Baustelle=Construction site|Helm=Helmet
        Motorrad=Motorcycle|Kiste=Crate|Kochtopf=Cooking pot|Krocket=Croquet|Krücke=Crutch|Staudamm=Dam|Schreibtisch=Desk|Telefon=Telephone|Windel=Diaper
        Digitaluhr=Digital clock|Armbanduhr=Wristwatch|Tisch=Table|Esstisch=Dining table|Spüllappen=Dishcloth|Spülmaschine=Dishwasher|Küche=Kitchen
        Bremse=Brake|Hafen=Harbor|Hundeschlitten=Dog sled|Schlitten=Sled|Schnee=Snow|Kuppel=Dome|Fußmatte=Doormat|Bohrinsel=Oil rig|Trommel=Drum
        Trommelstock=Drumstick|Ventilator=Fan|E-Gitarre=Electric guitar|Lokomotive=Locomotive|Fernseher=TV|Wohnzimmer=Living room|Briefumschlag=Envelope
        Brief=Letter|Espressomaschine=Espresso machine|Puder=Powder|Schminke=Makeup|Federboa=Feather boa|Aktenschrank=Filing cabinet|Feuerlöschboot=Fireboat
        Feuerwehr=Fire department|Kaminschirm=Fire screen|Kamin=Fireplace|Fahnenmast=Flagpole|Fahne=Flag|Flöte=Flute|Klappstuhl=Folding chair|Stuhl=Chair
        Footballhelm=Football helmet|Gabelstapler=Forklift|Brunnen=Fountain|Füller=Fountain pen|Himmelbett=Four-poster bed|Bett=Bed|Güterwagen=Freight car
        Pfanne=Frying pan|Pelzmantel=Fur coat|Mantel=Coat|Müllwagen=Garbage truck|Lastwagen=Truck|Gasmaske=Gas mask|Tankstelle=Gas station|Kelch=Goblet
        Golfwagen=Golf cart|Gondel=Gondola|Venedig=Venice|Abendkleid=Evening dress|Klavier=Piano|Gewächshaus=Greenhouse|Garten=Garden
        Kühlergrill=Radiator grille|Supermarkt=Supermarket|Haarspange=Hair clip|Haarspray=Hairspray|Panzer=Tank|Wäschekorb=Laundry basket|Korb=Basket
        Föhn=Hair dryer|Taschentuch=Handkerchief|Festplatte=Hard drive|Mundharmonika=Harmonica|Harfe=Harp|Mähdrescher=Combine harvester|Landwirtschaft=Farming
        Beil=Hatchet|Heimkino=Home theater|Waben=Honeycomb|Honig=Honey|Haken=Hook|Reifrock=Hoop skirt|Reck=Horizontal bar|Pferdekutsche=Horse carriage
        Sanduhr=Hourglass|MP3-Spieler=MP3 player|Bügeleisen=Iron|Kürbis=Pumpkin|Geländewagen=Off-road vehicle|Trikot=Jersey|T-Shirt=T-shirt|Spiel=Game
        Rikscha=Rickshaw|Knieschoner=Knee pad|Knoten=Knot|Seil=Rope|Laborkittel=Lab coat|Schöpfkelle=Ladle|Lampe=Lamp|Rasenmäher=Lawn mower
        Objektivdeckel=Lens cap|Kamera=Camera|Brieföffner=Letter opener|Bibliothek=Library|Rettungsboot=Lifeboat|Feuerzeug=Lighter
        Kreuzfahrtschiff=Cruise ship|Lippenstift=Lipstick|Halbschuh=Loafer|Creme=Cream|Lautsprecher=Speaker|Lupe=Magnifying glass|Sägewerk=Sawmill
        Kompass=Compass|Posttasche=Mail bag|Briefkasten=Mailbox|Badeanzug=Swimsuit|Gullydeckel=Manhole cover|Straße=Street|Rassel=Rattle|Maske=Mask
        Streichholz=Match|Maibaum=Maypole|Labyrinth=Maze|Messbecher=Measuring cup|Arzneischrank=Medicine cabinet|Stein=Stone|Mikrofon=Microphone
        Mikrowelle=Microwave|Milchkanne=Milk can|Kleinbus=Minibus|Minirock=Miniskirt|Rock=Skirt|Rakete=Rocket|Handschuh=Glove|Schüssel=Bowl|Wohnmobil=Camper
        Oldtimer=Vintage car|Kloster=Monastery|Bildschirm=Screen|Mofa=Moped|Roller=Scooter|Mörser=Mortar|Doktorhut=Graduation cap|Abschluss=Graduation
        Moschee=Mosque|Moskitonetz=Mosquito net|Motorroller=Motor scooter|Mountainbike=Mountain bike|Zelt=Tent|Computermaus=Computer mouse
        Mausefalle=Mousetrap|Umzugswagen=Moving van|Maulkorb=Muzzle|Nagel=Nail|Halskrause=Neck brace|Halskette=Necklace|Schmuck=Jewelry
        Babyflasche=Baby bottle|Denkmal=Monument|Okarina=Ocarina|Tacho=Speedometer|Ölfilter=Oil filter|Orgel=Organ|Oszilloskop=Oscilloscope
        Ochsenkarren=Ox cart|Sauerstoffmaske=Oxygen mask|Verpackung=Packaging|Paddel=Paddle|Schaufelrad=Paddle wheel|Vorhängeschloss=Padlock|Pinsel=Brush
        Schlafanzug=Pajamas|Palast=Palace|Panflöte=Pan flute|Küchenrolle=Paper towels|Fallschirm=Parachute|Barren=Parallel bars|Parkbank=Park bench|Bank=Bench
        Parkuhr=Parking meter|Personenwagen=Passenger car|Terrasse=Patio|Telefonzelle=Phone booth|Sockel=Pedestal|Federmäppchen=Pencil case|Schule=School
        Anspitzer=Pencil sharpener|Parfüm=Perfume|Petrischale=Petri dish|Labor=Laboratory|Kopierer=Copier|Büro=Office|Plektrum=Pick|Pickelhaube=Spiked helmet
        Gartenzaun=Picket fence|Pick-up=Pickup|Steg=Pier|Sparschwein=Piggy bank|Tablettendose=Pill box|Medikament=Medicine|Kissen=Pillow
        Tischtennis=Table tennis|Windrad=Wind turbine|Piratenschiff=Pirate ship|Krug=Jug|Hobel=Hand plane|Plastiktüte=Plastic bag|Tüte=Carrier bag
        Abtropfgestell=Dish rack|Pflug=Plow|Pümpel=Plunger|Mast=Pole|Polizei=Police|Billard=Billiards|Topfpflanze=Potted plant|Pflanze=Plant
        Töpferscheibe=Potter's wheel|Bohrmaschine=Drill|Gebetsteppich=Prayer rug|Teppich=Carpet|Drucker=Printer|Gefängnis=Prison|Geschoss=Projectile
        Beamer=Projector|Eishockey=Ice hockey|Boxsack=Punching bag|Handtasche=Handbag|Feder=Feather|Steppdecke=Quilt|Decke=Blanket|Rennwagen=Racing car
        Tennisschläger=Tennis racket|Heizkörper=Radiator|Radioteleskop=Radio telescope|Regentonne=Rain barrel|Angelrolle=Fishing reel|Angeln=Fishing
        Spiegelreflexkamera=SLR camera|Kühlschrank=Refrigerator|Fernbedienung=Remote control|Schaukelstuhl=Rocking chair|Grill=Barbecue|Radiergummi=Eraser
        Lineal=Ruler|Turnschuh=Sneaker|Tresor=Safe|Sicherheitsnadel=Safety pin|Salzstreuer=Salt shaker|Sandale=Sandal|Saxofon=Saxophone|Scheide=Sheath
        Waage=Scale|Schulbus=School bus|Segelschiff=Sailing ship|Anzeigetafel=Scoreboard|Stadion=Stadium|Schraube=Screw|Schraubenzieher=Screwdriver
        Sicherheitsgurt=Seat belt|Nähmaschine=Sewing machine|Schild=Shield|Schuhgeschäft=Shoe store|Schiebetür=Sliding door|Einkaufskorb=Shopping basket
        Einkaufen=Shopping|Einkaufswagen=Shopping cart|Schaufel=Shovel|Duschhaube=Shower cap|Duschvorhang=Shower curtain|Vorhang=Curtain|Skifahren=Skiing
        Sturmhaube=Ski mask|Schlafsack=Sleeping bag|Rechenschieber=Slide rule|Spielautomat=Slot machine|Schnorchel=Snorkel|Tauchen=Diving
        Schneemobil=Snowmobile|Schneepflug=Snowplow|Seifenspender=Soap dispenser|Fußball=Soccer|Socke=Sock|Solaranlage=Solar panels|Suppe=Soup|Essen=Food
        Heizlüfter=Space heater|Spaceshuttle=Space shuttle|Raumfahrt=Space travel|Pfannenwender=Spatula|Motorboot=Motorboat|Spinnennetz=Spider web
        Spindel=Spindle|Sportwagen=Sports car|Scheinwerfer=Spotlight|Bühne=Stage|Konzert=Concert|Dampflok=Steam locomotive|Brücke=Bridge|Steeldrum=Steel drum
        Stethoskop=Stethoscope|Arzt=Doctor|Stola=Stole|Mauer=Wall|Steinmauer=Stone wall|Stoppuhr=Stopwatch|Herd=Stove|Sieb=Sieve|Straßenbahn=Streetcar
        Trage=Stretcher|Tempel=Temple|U-Boot=Submarine|Anzug=Suit|Sonnenuhr=Sundial|Sonnenbrille=Sunglasses|Brille=Glasses|Sonnencreme=Sunscreen
        Hängebrücke=Suspension bridge|Wattestäbchen=Cotton swab|Pullover=Sweater|Pulli=Pullover|Badehose=Swimming trunks|Schaukel=Swing|Spielplatz=Playground
        Schalter=Switch|Spritze=Syringe|Tischlampe=Table lamp|Tonbandgerät=Tape recorder|Teekanne=Teapot|Tee=Tea|Teddy=Teddy bear|Spielzeug=Toy
        Strohdach=Thatched roof|Haus=House|Fingerhut=Thimble|Dreschmaschine=Threshing machine|Thron=Throne|Dach=Roof|Tabakladen=Tobacco shop|Toilette=Toilet
        Fackel=Torch|Totempfahl=Totem pole|Abschleppwagen=Tow truck|Spielzeugladen=Toy store|Traktor=Tractor|Lkw=Heavy truck|Tablett=Tray
        Trenchcoat=Trench coat|Dreirad=Tricycle|Stativ=Tripod|Triumphbogen=Triumphal arch|Oberleitungsbus=Trolleybus|Posaune=Trombone|Wanne=Tub
        Drehkreuz=Turnstile|Schreibmaschine=Typewriter|Regenschirm=Umbrella|Schirm=Parasol|Einrad=Unicycle|Staubsauger=Vacuum cleaner|Blume=Flower
        Gewölbe=Vault|Samt=Velvet|Stoff=Fabric|Automat=Vending machine|Messgewand=Vestment|Viadukt=Viaduct|Geige=Violin|Waffeleisen=Waffle iron
        Wanduhr=Wall clock|Geldbörse=Wallet|Kleiderschrank=Wardrobe|Kampfflugzeug=Fighter jet|Waschbecken=Sink|Waschmaschine=Washing machine
        Trinkflasche=Water bottle|Wasserkrug=Water jug|Wasserturm=Water tower|Turm=Tower|Pfeife=Whistle|Perücke=Wig|Fliegengitter=Window screen|Fenster=Window
        Rollo=Blind|Wein=Wine|Flügel=Wing|Kochlöffel=Wooden spoon|Wolle=Wool|Wrack=Wreck|Segelboot=Sailboat|Jurte=Yurt|Webseite=Website
        Bildschirmfoto=Screenshot|Kreuzworträtsel=Crossword|Zeitung=Newspaper|Straßenschild=Street sign|Ampel=Traffic light|Speisekarte=Menu|Teller=Plate
        Feuertopf=Hot pot|Nachtisch=Dessert|Eis=Ice cream|Eis am Stiel=Popsicle|Brot=Bread|Brezel=Pretzel|Hotdog=Hot dog|Kartoffelbrei=Mashed potatoes
        Kohl=Cabbage|Gemüse=Vegetable|Brokkoli=Broccoli|Blumenkohl=Cauliflower|Gurke=Cucumber|Artischocke=Artichoke|Paprika=Bell pepper|Pilz=Mushroom
        Apfel=Apple|Obst=Fruit|Erdbeere=Strawberry|Zitrone=Lemon|Feige=Fig|Ananas=Pineapple|Banane=Banana|Jackfrucht=Jackfruit|Granatapfel=Pomegranate|Heu=Hay
        Nudeln=Noodles|Schokolade=Chocolate|Teig=Dough|Backen=Baking|Hackbraten=Meat loaf|Fleisch=Meat|Pastete=Pie|Rotwein=Red wine|Eierlikör=Eggnog
        Berg=Mountain|Alpen=Alps|Seifenblase=Soap bubble|Klippe=Cliff|Felsen=Rock|Korallenriff=Coral reef|Geysir=Geyser|Ufer=Shore|Küste=Coast
        Sandbank=Sandbar|Tal=Valley|Vulkan=Volcano|Bräutigam=Groom|Hochzeit=Wedding|Raps=Rapeseed|Feld=Field|Gänseblümchen=Daisy|Orchidee=Orchid|Mais=Corn
        Eichel=Acorn|Hagebutte=Rose hip|Kastanie=Chestnut|Maiskolben=Corncob|Toilettenpapier=Toilet paper""") }

    /** What is in a photo: the index keeps the German words of [ImageLabels], this is how they are shown and searched. */
    fun thing(de: String): String = if (Tr.en) photo[de] ?: PhotoMore.labelEn(de) ?: de else de
}
