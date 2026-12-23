package com.multiapp.data

/**
 * German names of everything ML Kit's labeling model knows (its 447 English labels), the second look of [ImageLabeler]
 * (quality 3A). Nothing after the "=": too vague to search for („Standing“, „Fun“), such a label is left out. The words are
 * those of [ImageLabels] wherever both know the thing, so one thing is one circle in „Entdecken“.
 */
internal object MlLabels {
    /** a label counts from this score on */
    const val MIN = 0.80f

    private const val TABLE = """
Team=Gruppe|Bonfire=Lagerfeuer|Comics=Comic|Himalayan=Katze|Iceberg=Eisberg|Bento=Essen|Laundry=Wäsche|Sink=Waschbecken|Toy=Spielzeug|Statue=Statue|Cheeseburger=Burger
Tractor=Traktor|Sled=Schlitten|Aquarium=Aquarium|Circus=Zirkus|Mascot=Maskottchen|Sitting=|Beard=Bart|Bridge=Brücke|Tights=Strumpfhose|Bird=Vogel|Rafting=Rafting|Park=Park
Doll=Puppe|Factory=Fabrik|Graduation=Abschluss|Porcelain=Porzellan|Twig=Zweig|Petal=Blüte|Cushion=Kissen|Sunglasses=Sonnenbrille|Infrastructure=|Ferris wheel=Riesenrad
Pomacentridae=Fisch|Wetsuit=Neoprenanzug|Shetland sheepdog=Hund|Brig=Segelschiff|Watercolor paint=Gemälde|Competition=Wettkampf|Cliff=Klippe|Badminton=Badminton|Safari=Safari
Bicycle=Fahrrad|Stadium=Stadion|Diwali=Diwali|Boat=Boot|Smile=Lächeln|Surfboard=Surfbrett|Fast food=Fast Food|Sunset=Sonnenuntergang|Hot dog=Hotdog|Shorts=Shorts|Bus=Bus
Bullfighting=Stierkampf|Sky=Himmel|Gerbil=Rennmaus|Rock=Felsen|Interaction=|Dress=Kleid|Toe=Zehen|Pest=Insekt|Bear=Bär|Eating=Essen|Tower=Turm|Brick=Ziegel|Junk=Müll
Person=Person|Windsurfing=Windsurfen|Swimwear=Badeanzug|Roller=|Camping=Camping|Playground=Spielplatz|Bathroom=Bad|Laugh=Lächeln|Balloon=Luftballon|Concert=Konzert|Prom=Abschlussball
Construction=Baustelle|Product=|Reef=Korallenriff|Picnic=Picknick|Wreath=Kranz|Wheelbarrow=Schubkarre|Boxer=Hund|Necklace=Halskette|Bracelet=Armband|Casino=Casino|Windshield=Windschutzscheibe
Stairs=Treppe|Computer=Computer|Cookware and bakeware=Kochgeschirr|Monochrome=Schwarz-Weiß|Chair=Stuhl|Poster=Plakat|Bar=Bar|Shipwreck=Wrack|Pier=Steg|Community=|Caving=Höhle|Cave=Höhle
Tie=Krawatte|Cabinetry=Schrank|Underwater=Unterwasser|Clown=Clown|Nightclub=Disco|Cycling=Radfahren|Comet=Komet|Mortarboard=Doktorhut|Track=Gleis|Christmas=Weihnachten|Church=Kirche
Clock=Uhr|Dude=Person|Cattle=Rind|Jungle=Dschungel|Desk=Schreibtisch|Curling=Curling|Cuisine=Essen|Cat=Katze|Juice=Saft|Couscous=Couscous|Screenshot=Bildschirmfoto|Crew=Gruppe
Skyline=Skyline|Youth=Person|Stuffed toy=Kuscheltier|Cookie=Keks|Tile=Fliesen|Hanukkah=Chanukka|Crochet=Häkeln|Skateboarder=Skateboard|Clipper=Segelschiff|Nail=Fingernagel|Cola=Cola
Cutlery=Besteck|Menu=Speisekarte|Costume=Kostüm|Sari=Sari|Plush=Kuscheltier|Pocket=|Neon=Neonlicht|Icicle=Eiszapfen|Pasteles=Essen|Chain=Kette|Dance=Tanz|Dune=Düne|Santa claus=Weihnachtsmann
Thanksgiving=Erntedank|Tuxedo=Smoking|Mouth=Mund|Desert=Wüste|Dinosaur=Dinosaurier|Mufti=|Fire=Feuer|Bedroom=Schlafzimmer|Goggles=Schutzbrille|Dragon=Drache|Couch=Sofa|Sledding=Schlitten
Cap=Mütze|Whiteboard=Whiteboard|Hat=Hut|Gelato=Eis|Cavalier=Hund|Beanie=Mütze|Jersey=Trikot|Scarf=Schal|Vacation=Urlaub|Pitch=Sportplatz|Blackboard=Tafel|Deejay=DJ|Monument=Denkmal
Bumper=Stoßstange|Longboard=Skateboard|Waterfowl=Wasservogel|Flesh=|Net=Netz|Icing=Zuckerguss|Dalmatian=Dalmatiner|Speedboat=Motorboot|Trunk=Baumstamm|Coffee=Kaffee|Soccer=Fußball
Ragdoll=Katze|Food=Essen|Standing=|Fiction=|Fruit=Obst|Pho=Suppe|Sparkler=Wunderkerze|Presentation=Präsentation|Swing=Schaukel|Cairn terrier=Hund|Forest=Wald|Flag=Fahne|Frigate=Schiff
Foot=Fuß|Jacket=Jacke|Gun=Waffe|Pillow=Kissen|Firearm=Waffe|Bathing=Baden|Glacier=Gletscher|Gymnastics=Turnen|Ear=Ohr|Flora=Pflanze|Shell=Muschel|Grandparent=Großeltern|Ruins=Ruine
Eyelash=Wimpern|Bunk bed=Etagenbett|Balance=|Backpacking=Wandern|Horse=Pferd|Glitter=Glitzer|Saucer=Untertasse|Hair=Haare|Miniature=Miniatur|Crowd=Menschenmenge|Curtain=Vorhang|Icon=
Pixie-bob=Katze|Herd=Tierherde|Insect=Insekt|Ice=Eis|Bangle=Armband|Flap=|Jewellery=Schmuck|Knitting=Stricken|Centrepiece=Tischdeko|Outerwear=Jacke|Love=|Muscle=Muskeln|Motorcycle=Motorrad
Money=Geld|Mosque=Moschee|Tableware=Geschirr|Ballroom=Ballsaal|Kayak=Kajak|Leisure=|Receipt=Kassenzettel|Lake=See|Lighthouse=Leuchtturm|Bridle=Zaumzeug|Leather=Leder|Horn=Horn|Strap=
Lego=Lego|Scuba diving=Tauchen|Leggings=Leggings|Pool=Pool|Musical instrument=Instrument|Musical=Musical|Metal=Metall|Moon=Mond|Blazer=Anzug|Marriage=Hochzeit|Mobile phone=Handy|Militia=Militär
Tablecloth=Tischdecke|Party=Party|Nebula=Nebel (Weltall)|News=Nachrichten|Newspaper=Zeitung|Primate=Affe|Piano=Klavier|Plant=Pflanze|Passport=Reisepass|Penguin=Pinguin|Shikoku=Hund
Palace=Palast|Doily=Spitzendeckchen|Polo=Polo|Paper=Papier|Pop music=Konzert|Skiff=Boot|Pizza=Pizza|Pet=Haustier|Quilting=Steppdecke|Cage=Käfig|Skateboard=Skateboard|Surfing=Surfen
Rugby=Rugby|Lipstick=Lippenstift|River=Fluss|Race=Rennen|Rowing=Rudern|Road=Straße|Running=Laufen|Room=Zimmer|Roof=Dach|Star=Stern|Sports=Sport|Shoe=Schuh|Tubing=|Space=Weltall|Sleep=Schlafen
Skin=Haut|Swimming=Schwimmen|School=Schule|Sushi=Sushi|Loveseat=Sofa|Superman=Superheld|Cool=|Skiing=Skifahren|Submarine=U-Boot|Song=|Class=Schule|Skyscraper=Hochhaus|Volcano=Vulkan
Television=Fernseher|Rein=Zügel|Tattoo=Tattoo|Train=Zug|Handrail=Geländer|Cup=Tasse|Vehicle=Fahrzeug|Handbag=Handtasche|Lampshade=Lampe|Event=Veranstaltung|Wine=Wein|Wing=Flügel|Wheel=Rad
Wakeboarding=Wakeboarden|Web page=Webseite|Zoo=Zoo|Monkey=Affe|Ranch=Ranch|Fishing=Angeln|Heart=Herz|Cotton=Baumwolle|Cappuccino=Cappuccino|Bread=Brot|Sand=Sand|Soldier=Soldat|Museum=Museum
Helicopter=Hubschrauber|Mountain=Berg|Duck=Ente|Soil=Erde|Turtle=Schildkröte|Crocodile=Krokodil|Musician=Musiker|Sneakers=Turnschuh|Wool=Wolle|Ring=Ring|Singer=Sänger|Carnival=Karneval
Snowboarding=Snowboarden|Waterskiing=Wasserski|Wall=Wand|Rocket=Rakete|Countertop=Arbeitsplatte|Beach=Strand|Rainbow=Regenbogen|Branch=Ast|Moustache=Bart|Garden=Garten|Gown=Abendkleid
Field=Feld|Dog=Hund|Superhero=Superheld|Flower=Blume|Placemat=Platzdeckchen|Subwoofer=Lautsprecher|Cathedral=Kathedrale|Building=Gebäude|Airplane=Flugzeug|Fur=Fell|Bull=Stier|Bench=Bank
Temple=Tempel|Butterfly=Schmetterling|Model=|Marathon=Marathon|Needlework=Handarbeit|Kitchen=Küche|Castle=Burg|Aurora=Polarlicht|Larva=Larve|Racing=Rennen|Human=Person|Airliner=Flugzeug
Dam=Staudamm|Textile=Stoff|Groom=Bräutigam|Fun=|Steaming=Dampf|Vegetable=Gemüse|Unicycle=Einrad|Jeans=Jeans|Flowerpot=Topfpflanze|Drawer=Schublade|Cake=Kuchen|Armrest=Armlehne
Aviation=Flugzeug|Aggression=|Fog=Nebel|Fireworks=Feuerwerk|Farm=Bauernhof|Seal=Robbe|Shelf=Regal|Bangs=Haare|Lightning=Blitz|Van=Van|Sphynx=Katze|Tire=Reifen|Denim=Jeans|Prairie=Wiese
Snorkeling=Schnorcheln|Umbrella=Regenschirm|Asphalt=Asphalt|Sailboat=Segelboot|Basset hound=Basset|Pattern=Muster|Supper=Essen|Veil=Schleier|Waterfall=Wasserfall|Animal=Tier|Lunch=Essen
Odometer=Tacho|Baby=Baby|Glasses=Brille|Car=Auto|Aircraft=Flugzeug|Hand=Hand|Rodeo=Rodeo|Canyon=Schlucht|Meal=Essen|Softball=Softball|Alcohol=Alkohol|Bride=Braut|Swamp=Sumpf|Pie=Kuchen
Bag=Tasche|Joker=Kostüm|Supervillain=Kostüm|Army=Militär|Canoe=Kanu|Selfie=Selfie|Rickshaw=Rikscha|Barn=Scheune|Archery=Bogenschießen|Aerospace engineering=Raumfahrt|Child=Kind|Storm=Sturm|Helmet=Helm
"""

    val de: Map<String, String> by lazy {
        TABLE.split('|', '\n').filter { '=' in it }.associate { it.substringBefore('=').trim() to it.substringAfter('=').trim() }
    }

    /** back to English (the first label with that name), for [EnglishWords.thing] */
    private val en: Map<String, String> by lazy { HashMap<String, String>().apply { de.forEach { (e, d) -> if (d.isNotEmpty()) putIfAbsent(d, e) } } }
    fun english(de: String): String? = en[de]

    val people = setOf("Lächeln", "Bart", "Gruppe", "Person", "Zehen", "Mund", "Fingernagel", "Fuß", "Ohr", "Haare", "Haut", "Wimpern", "Muskeln", "Großeltern",
        "Menschenmenge", "Soldat", "Musiker", "Sänger", "Bräutigam", "Braut", "Baby", "Kind", "Hand", "Selfie", "Tanz", "DJ", "Clown", "Tattoo")
    val animals = setOf("Tier", "Tierherde", "Wasservogel", "Rennmaus", "Stier", "Larve", "Haustier", "Vogel", "Hund", "Katze", "Bär", "Rind", "Pferd", "Insekt", "Affe",
        "Pinguin", "Ente", "Schildkröte", "Krokodil", "Schmetterling", "Robbe", "Fisch", "Dalmatiner", "Basset")

    /** Labels with their scores → German words from [MIN] on, best first, each word once. */
    fun words(labels: List<Pair<String, Float>>, min: Float = MIN): List<Pair<String, Float>> =
        labels.filter { it.second >= min }.sortedByDescending { it.second }
            .mapNotNull { (l, s) -> (de[l] ?: l).takeIf { it.isNotEmpty() }?.let { it to s } }.distinctBy { it.first }

    /** The new part's words first, then what only the old part saw. */
    fun join(first: List<Pair<String, Float>>, more: List<Pair<String, Float>>): List<Pair<String, Float>> {
        val have = first.mapTo(HashSet()) { it.first }
        return first + more.filter { it.first !in have }.take(ImageLabels.MAX)
    }
}
