package com.topgames.core.games

// The questions of Atlas Trivia, all written for this game. One question a line:
//   topic | tier | question | right answer ; three wrong answers | a short fact shown afterwards
// Topics: G geography, N nature, S science, H history. Tier 1 easy, 2 medium, 3 hard.
// Only settled facts: no records that change, no disputed borders, no brand names.

internal val AtlasGeography = """
G|1|Which is the largest ocean on Earth?|Pacific;Atlantic;Indian;Arctic|The Pacific covers about a third of the planet's surface.
G|2|Which is the smallest of the five oceans?|Arctic;Indian;Southern;Atlantic|The Arctic Ocean is the smallest and shallowest ocean.
G|1|What is the largest hot desert in the world?|Sahara;Gobi;Kalahari;Atacama|The Sahara stretches across much of North Africa.
G|1|Which is the largest continent by area?|Asia;Africa;North America;Europe|Asia covers about a third of all the land on Earth.
G|2|Which is the smallest continent by area?|Australia;Europe;Antarctica;South America|Australia is the smallest of the seven continents.
G|1|What is the highest mountain above sea level?|Mount Everest;K2;Kilimanjaro;Mont Blanc|Everest rises about 8,849 metres above sea level.
G|2|Mount Everest sits on the border of Nepal and which country?|China;India;Bhutan;Pakistan|Its north side lies in the Tibet region of China.
G|2|What is the highest mountain in Africa?|Kilimanjaro;Mount Kenya;Mount Stanley;Table Mountain|Kilimanjaro, in Tanzania, is about 5,895 metres high.
G|1|Which river flows through Cairo?|Nile;Congo;Niger;Tigris|The Nile flows north through Egypt to the Mediterranean.
G|1|Which river flows through London?|Thames;Seine;Severn;Danube|The Thames runs through London to the North Sea.
G|1|Which river flows through Paris?|Seine;Loire;Rhine;Rhone|The Seine winds through the heart of Paris.
G|2|Which river flows through both Vienna and Budapest?|Danube;Rhine;Elbe;Volga|The Danube passes through four capital cities.
G|3|What is the longest river in Europe?|Volga;Danube;Rhine;Dnieper|The Volga flows through Russia into the Caspian Sea.
G|1|Which is the largest country by area?|Russia;Canada;China;Brazil|Russia spans eleven time zones.
G|3|Which is the second largest country by area?|Canada;China;United States;Brazil|Canada is second only to Russia.
G|1|Which country is shaped like a boot?|Italy;Greece;Chile;Portugal|Italy's peninsula looks like a boot kicking a ball, Sicily.
G|1|Which very salty lake lets people float with ease?|Dead Sea;Red Sea;Black Sea;Lake Geneva|The Dead Sea is many times saltier than the ocean.
G|3|Which is the largest lake on Earth by area?|Caspian Sea;Lake Superior;Lake Victoria;Lake Baikal|Despite its name the Caspian Sea is a lake.
G|3|Which is the deepest lake in the world?|Lake Baikal;Lake Tanganyika;Lake Superior;Lake Titicaca|Lake Baikal in Siberia is over 1,600 metres deep.
G|2|Which is the largest island in the world, not counting continents?|Greenland;New Guinea;Borneo;Madagascar|Greenland is about four times the size of France.
G|1|The Great Barrier Reef lies off the coast of which country?|Australia;Brazil;Mexico;Indonesia|It is the largest coral reef system on Earth.
G|2|In which country is the old Inca city of Machu Picchu?|Peru;Mexico;Chile;Ecuador|Machu Picchu sits high in the Andes of Peru.
G|1|Which mountain range runs down the west side of South America?|Andes;Alps;Rockies;Himalayas|The Andes are the longest mountain range on land.
G|2|Which mountains lie on the border of France and Spain?|Pyrenees;Alps;Apennines;Carpathians|The small country of Andorra sits in the Pyrenees.
G|3|Which mountains are often taken as the border of Europe and Asia?|Ural Mountains;Caucasus;Altai;Carpathians|The Urals run north to south through Russia.
G|2|Which island country is called the land of fire and ice?|Iceland;Japan;New Zealand;Ireland|Iceland has both glaciers and active volcanoes.
G|1|Which line divides the Earth into northern and southern halves?|The Equator;The Prime Meridian;The Tropic of Cancer;The Arctic Circle|The Equator is at 0 degrees of latitude.
G|2|The Prime Meridian runs through which part of London?|Greenwich;Camden;Westminster;Richmond|Longitude is measured east and west from Greenwich.
G|2|The Panama Canal joins which two oceans?|Atlantic and Pacific;Atlantic and Indian;Pacific and Indian;Arctic and Atlantic|Ships use it to avoid sailing round South America.
G|2|The Suez Canal links the Mediterranean with which sea?|Red Sea;Black Sea;Caspian Sea;North Sea|It runs through Egypt and opened in 1869.
G|2|Which narrow strait lies between Spain and Morocco?|Strait of Gibraltar;Bosphorus;Strait of Dover;Bering Strait|It joins the Atlantic to the Mediterranean.
G|3|In which country is the historic city of Timbuktu?|Mali;Niger;Chad;Senegal|Timbuktu was a great centre of learning in the past.
G|1|Which US state is a group of islands in the Pacific?|Hawaii;Alaska;Florida;California|Hawaii's islands were made by volcanoes.
G|2|What is the largest US state by area?|Alaska;Texas;California;Montana|Alaska is more than twice the size of Texas.
G|1|Most of the Amazon rainforest lies in which country?|Brazil;Peru;Colombia;Argentina|About 60 percent of the Amazon is in Brazil.
G|3|Angel Falls, the highest waterfall, is in which country?|Venezuela;Brazil;Canada;Norway|Its water drops about 979 metres.
G|3|Victoria Falls lies between Zambia and which country?|Zimbabwe;Kenya;Botswana;Angola|It sits on the Zambezi River.
G|1|Niagara Falls lies on the border of the United States and which country?|Canada;Mexico;Cuba;Greenland|The falls are on the Niagara River.
G|2|Which desert covers much of Mongolia and northern China?|Gobi;Sahara;Kalahari;Namib|The Gobi is a cold desert with snowy winters.
G|1|Which Italian city has canals instead of streets?|Venice;Florence;Milan;Naples|Venice is built on more than a hundred small islands.
G|1|Which city is nicknamed the Big Apple?|New York;Chicago;Los Angeles;Boston|New York is the largest city in the United States.
G|1|In which country is the Taj Mahal?|India;Pakistan;Iran;Nepal|It stands in the city of Agra.
G|1|In which country are the pyramids of Giza?|Egypt;Mexico;Sudan;Peru|They stand on the edge of Cairo.
G|1|In which country is the Great Wall?|China;Mongolia;Japan;Korea|It was built over many centuries.
G|1|In which city is the Colosseum?|Rome;Athens;Paris;Madrid|The great arena is almost 2,000 years old.
G|1|In which city is the Eiffel Tower?|Paris;Lyon;Brussels;Vienna|It was finished in 1889.
G|1|In which city is the Statue of Liberty?|New York;Washington;Boston;Philadelphia|It stands on Liberty Island in New York Harbor.
G|2|In which country is the great red rock called Uluru?|Australia;South Africa;United States;Morocco|Uluru is sacred to the Anangu people.
G|2|Which country is famous for its deep sea inlets called fjords?|Norway;Spain;Egypt;Poland|Glaciers carved Norway's fjords long ago.
G|3|The Kalahari Desert lies mostly in which country?|Botswana;Egypt;Kenya;Ghana|It also reaches into Namibia and South Africa.
G|1|Which continent has no countries?|Antarctica;Australia;Africa;Europe|Scientists visit Antarctica but it has no nations.
G|1|How many continents are usually counted?|Seven;Five;Six;Nine|Africa, Antarctica, Asia, Australia, Europe and the two Americas.
G|2|The city of Istanbul lies on two continents. Which country is it in?|Turkey;Greece;Egypt;Russia|The Bosphorus splits Istanbul between Europe and Asia.
G|1|Which ocean lies between Africa and Australia?|Indian;Atlantic;Pacific;Arctic|The Indian Ocean is the third largest.
G|3|Which sea lies between Italy and the Balkan coast?|Adriatic;Aegean;Baltic;Caspian|Venice sits at its northern end.
G|1|In which country is Mount Fuji?|Japan;China;South Korea;Nepal|Fuji is a volcano that last erupted in 1707.
G|2|Which country is made up of thousands of islands between Asia and Australia?|Indonesia;Japan;Philippines;Madagascar|Indonesia stretches over more than 5,000 kilometres of sea.
G|2|In which country is the very dry Atacama Desert?|Chile;Spain;Egypt;Australia|Some parts of it go years without a drop of rain.
G|2|Into which ocean does the Amazon River flow?|Atlantic;Pacific;Indian;Southern|It pours more water into the sea than any other river.
G|2|Greenland is part of which kingdom?|Denmark;Norway;Sweden;United Kingdom|Greenland runs most of its own affairs.
G|3|Which country was once called Abyssinia?|Ethiopia;Somalia;Eritrea;Sudan|Ethiopia is one of the oldest nations in the world.
G|2|Which country was once called Persia?|Iran;Iraq;Turkey;Syria|The name Iran has been used officially since 1935.
G|2|Which country was once called Siam?|Thailand;Cambodia;Laos;Myanmar|Siam became Thailand in 1939.
G|2|Which country was once called Ceylon?|Sri Lanka;Malaysia;Bangladesh;Maldives|Ceylon became Sri Lanka in 1972.
G|2|Which city was once called Constantinople?|Istanbul;Athens;Cairo;Venice|It was renamed Istanbul in the last century.
G|3|What is the largest country in Africa by area?|Algeria;Nigeria;Egypt;Sudan|Most of Algeria lies in the Sahara.
G|1|What is the largest country in South America?|Brazil;Argentina;Peru;Colombia|Brazil covers almost half of the continent.
G|3|Which country has the longest coastline in the world?|Canada;Russia;Australia;Norway|Canada's many islands give it a very long shore.
G|1|Which country is famous for windmills, tulips and canals?|Netherlands;Belgium;Denmark;Switzerland|Much of the Netherlands lies below sea level.
G|1|Which country is also a whole continent?|Australia;Greenland;Antarctica;India|Australia is the only country that fills a continent.
G|1|On which continent are the Himalayas?|Asia;Europe;Africa;South America|The world's ten highest peaks are all in Asia.
G|1|On which continent are the Rocky Mountains?|North America;South America;Europe;Asia|The Rockies run from Canada to New Mexico.
G|2|What do we call land with water on three sides?|Peninsula;Island;Plateau;Delta|Spain and Portugal sit on the Iberian Peninsula.
G|2|What do we call the fan of land where a river splits before the sea?|Delta;Estuary;Canyon;Lagoon|The Nile delta is one of the most famous.
G|1|What do we call a mountain that can erupt with lava?|Volcano;Glacier;Geyser;Canyon|Volcanoes are found where plates of the Earth's crust meet.
G|2|What is a hot spring that shoots water into the air called?|Geyser;Fjord;Lagoon;Oasis|Iceland and Yellowstone are famous for geysers.
G|2|What is a green, watered place in a desert called?|Oasis;Dune;Mesa;Steppe|Oases are fed by water from under the ground.
G|3|Which canyon was carved by the Colorado River?|Grand Canyon;Fish River Canyon;Copper Canyon;Colca Canyon|The Grand Canyon is in Arizona.
G|2|Which country has the most people in Africa?|Nigeria;Egypt;Ethiopia;Kenya|Nigeria is home to over 200 million people.
G|3|Which two countries share the longest land border?|Canada and the United States;Russia and China;Argentina and Chile;India and China|It runs for nearly 9,000 kilometres.
G|1|What is the frozen land at the top of the world called?|The Arctic;The Antarctic;The tundra belt;The Sahel|The North Pole lies in the Arctic Ocean.
"""

internal val AtlasNature = """
N|1|What is the largest animal that has ever lived?|Blue whale;African elephant;Whale shark;Giraffe|A blue whale can be about 30 metres long.
N|1|What is the fastest land animal?|Cheetah;Lion;Horse;Greyhound|A cheetah can sprint at over 100 kilometres an hour.
N|1|What is the tallest animal?|Giraffe;Elephant;Camel;Ostrich|A tall giraffe can reach almost 6 metres.
N|1|What is the largest land animal?|African elephant;Hippopotamus;Rhinoceros;Giraffe|A big male can weigh over six tonnes.
N|1|Which is the largest bird?|Ostrich;Emu;Albatross;Eagle|Ostriches cannot fly but they run very fast.
N|1|How many legs does a spider have?|Eight;Six;Ten;Four|Spiders are arachnids, not insects.
N|1|How many legs does an insect have?|Six;Eight;Four;Ten|Every adult insect has six legs.
N|1|What do bees make from the nectar of flowers?|Honey;Milk;Silk;Wax paper|Bees store honey to feed the hive in winter.
N|1|What is a baby kangaroo called?|Joey;Cub;Kid;Pup|A joey grows in its mother's pouch.
N|1|What is a baby frog called?|Tadpole;Froglet bud;Larva fish;Spawnling|Tadpoles breathe with gills before they grow legs.
N|1|What is a group of lions called?|A pride;A pack;A herd;A flock|A pride is usually a few related lionesses and their cubs.
N|3|What is a group of crows called?|A murder;A parliament;A gaggle;A school|Many birds have odd group names.
N|1|What is a group of wolves called?|A pack;A pride;A swarm;A pod|Wolves hunt and live together in packs.
N|1|Which animal can change its colour to match its mood or place?|Chameleon;Zebra;Giraffe;Owl|Special skin cells let chameleons change colour.
N|1|What does a caterpillar turn into?|A butterfly or a moth;A beetle;A bee;A spider|It changes inside a case called a chrysalis or cocoon.
N|1|Which mammal can truly fly?|Bat;Flying squirrel;Sugar glider;Penguin|Flying squirrels only glide; bats flap their wings.
N|2|Which is the largest wild cat?|Tiger;Lion;Jaguar;Leopard|Siberian tigers are the biggest of all.
N|1|Which bird is often a sign of peace?|Dove;Crow;Vulture;Parrot|A dove with an olive branch stands for peace.
N|1|Which sea animal has eight arms?|Octopus;Starfish;Jellyfish;Crab|An octopus is very clever and can open jars.
N|2|How many hearts does an octopus have?|Three;One;Two;Four|Two hearts pump blood to the gills and one to the body.
N|2|Which bird can fly backwards?|Hummingbird;Sparrow;Swallow;Robin|Hummingbirds beat their wings very fast.
N|1|What do giant pandas mostly eat?|Bamboo;Fish;Berries;Grass seeds|A panda can spend half the day eating.
N|2|What do koalas mostly eat?|Eucalyptus leaves;Bamboo;Insects;Grass|Koalas sleep much of the day to save energy.
N|1|Where do polar bears live in the wild?|The Arctic;Antarctica;The Alps;Siberian forests|There are no polar bears at the South Pole.
N|2|In which half of the world do almost all wild penguins live?|Southern;Northern;Both equally;Only on the Equator|Only the Galapagos penguin lives right at the Equator.
N|2|What is a male deer called?|Stag;Doe;Fawn;Hind|A doe is a female and a fawn a young deer.
N|2|Which bird is the fastest when it dives?|Peregrine falcon;Golden eagle;Swift;Pelican|A diving peregrine can pass 300 kilometres an hour.
N|2|What is the largest fish in the sea?|Whale shark;Great white shark;Blue whale;Manta ray|A blue whale is a mammal, not a fish.
N|2|What is a female horse called?|Mare;Foal;Colt;Stallion|A young horse is a foal.
N|1|What is a young cow called?|Calf;Kid;Lamb;Foal|Young elephants and whales are calves too.
N|1|Which animal carries its shell home on its back?|Snail;Rabbit;Mole;Frog|A snail can pull its whole body inside.
N|2|Which reptile can live for more than 100 years?|Giant tortoise;Iguana;Gecko;Chameleon|Some giant tortoises have lived over 150 years.
N|1|How do fish breathe under water?|With gills;With lungs;Through their tails;They hold their breath|Gills take oxygen out of the water.
N|1|What do we call animals that eat only plants?|Herbivores;Carnivores;Omnivores;Insectivores|Cows, rabbits and elephants are herbivores.
N|1|What do we call animals that eat only meat?|Carnivores;Herbivores;Omnivores;Grazers|Lions and sharks are carnivores.
N|2|What do we call animals that eat both plants and meat?|Omnivores;Herbivores;Carnivores;Scavengers only|Bears and humans are omnivores.
N|2|Which gas do plants take in to make their food?|Carbon dioxide;Oxygen;Nitrogen;Helium|In return plants give out oxygen.
N|2|What is the name of the way plants make food from sunlight?|Photosynthesis;Digestion;Respiration;Pollination|It happens mostly in the leaves.
N|2|What makes leaves green?|Chlorophyll;Iron;Salt;Starch|Chlorophyll catches the energy in sunlight.
N|1|Which part of a plant takes up water from the soil?|Roots;Leaves;Petals;Seeds|Roots also hold the plant firmly in the ground.
N|3|Which kind of tree grows the tallest?|Coast redwood;Oak;Baobab;Palm|The tallest known redwood is over 115 metres.
N|1|On which tree do acorns grow?|Oak;Maple;Pine;Birch|An acorn holds the seed of a new oak.
N|1|What does a Venus flytrap catch and eat?|Insects;Mice;Fish;Seeds|Its leaves snap shut when an insect touches tiny hairs.
N|3|Which is the largest living reptile?|Saltwater crocodile;Komodo dragon;Anaconda;Leatherback turtle|Big males can be over 6 metres long.
N|2|What tiny sea creatures do blue whales mostly eat?|Krill;Sardines;Squid;Seaweed|A blue whale can eat tonnes of krill a day.
N|2|Which mammal lays eggs?|Platypus;Kangaroo;Bat;Dolphin|The platypus also has a bill like a duck.
N|2|What does a camel store in its hump?|Fat;Water;Milk;Air|The fat can be turned into energy when food is short.
N|3|How many legs does a lobster have?|Ten;Eight;Six;Twelve|Lobsters are decapods, which means ten feet.
N|3|What colour is a polar bear's skin under its fur?|Black;White;Pink;Grey|The black skin soaks up the sun's warmth.
N|3|Which can sting many times: a honeybee or a wasp?|A wasp;A honeybee;Both only once;Neither stings|A honeybee's barbed sting usually stays in the skin.
N|2|What is a baby swan called?|Cygnet;Gosling;Duckling;Chick-swan|Cygnets are often grey and fluffy.
N|1|What is a baby goat called?|Kid;Calf;Lamb;Cub|Goats can climb steep rocks and even trees.
N|1|Which animal is called the ship of the desert?|Camel;Horse;Elephant;Llama|Camels can go a long time without water.
N|2|What is a scientist who studies animals called?|Zoologist;Botanist;Geologist;Astronomer|Zoology is the study of animals.
N|2|What is a scientist who studies plants called?|Botanist;Zoologist;Chemist;Biologist of rocks|Botany is the study of plants.
N|2|What is a scientist who studies fossils and dinosaurs called?|Palaeontologist;Archaeologist;Geographer;Astronaut|Archaeologists study human history instead.
N|1|Which dinosaur had three horns on its face?|Triceratops;Stegosaurus;Tyrannosaurus;Diplodocus|Its name means three-horned face.
N|2|Which of these was a flying reptile that lived alongside the dinosaurs?|Pteranodon;Stegosaurus;Brachiosaurus;Velociraptor|Pterosaurs were reptiles, but not dinosaurs.
N|1|What is the outer layer of the Earth called?|Crust;Core;Mantle;Magma|The crust is thinnest under the oceans.
N|2|What is melted rock under the ground called?|Magma;Lava;Basalt;Ash|It is called lava once it comes out.
N|1|What is melted rock that flows out of a volcano called?|Lava;Magma;Steam;Clay|Lava can be hotter than 1,000 degrees Celsius.
N|1|What do we call balls of ice that fall from storm clouds?|Hail;Sleet;Snow;Dew|Hailstones grow as they are tossed up and down inside clouds.
N|1|How many colours are usually named in a rainbow?|Seven;Five;Six;Ten|Red, orange, yellow, green, blue, indigo and violet.
N|2|What is a scientist who studies the weather called?|Meteorologist;Geologist;Ecologist;Volcanologist|Meteorologists make weather forecasts.
N|1|Which animal can drop its tail to escape and grow a new one?|Lizard;Cat;Rabbit;Tortoise|Many lizards can regrow a shorter tail.
N|2|Which sea animal can grow back a lost arm?|Starfish;Crab;Seal;Squid|Some starfish can even grow a whole new body from one arm.
N|2|Which bird lays the largest eggs?|Ostrich;Eagle;Swan;Penguin|An ostrich egg can weigh over a kilogram.
N|1|What do we call the long winter sleep of some animals?|Hibernation;Migration;Camouflage;Moulting|Hedgehogs and some bears hibernate.
N|1|What is it called when birds fly to warmer places for the winter?|Migration;Hibernation;Nesting;Gliding|Arctic terns migrate further than any other bird.
N|1|Which African animal makes a sound like laughing?|Hyena;Zebra;Giraffe;Rhino|Spotted hyenas giggle when they are excited.
N|2|Which is the largest kind of penguin?|Emperor penguin;King penguin;Little penguin;Rockhopper penguin|Emperors can be over a metre tall.
N|3|Which fish is often called the fastest swimmer?|Sailfish;Tuna;Goldfish;Salmon|Sailfish raise a fin like a sail on their back.
N|3|Which animal has the heaviest brain?|Sperm whale;African elephant;Human;Blue whale|A sperm whale's brain can weigh about 8 kilograms.
N|2|Which is the largest kind of ape?|Gorilla;Chimpanzee;Orangutan;Gibbon|Gorillas live in the forests of central Africa.
N|3|Wild orangutans live only on Borneo and which other island?|Sumatra;Java;Madagascar;Sri Lanka|Orangutan means person of the forest.
N|1|The kiwi bird comes from which country?|New Zealand;Australia;Brazil;India|Kiwis cannot fly and come out at night.
N|2|Wild lemurs live only on which island?|Madagascar;Borneo;Cuba;Iceland|Madagascar has many animals found nowhere else.
N|1|Which of these is not an insect?|Spider;Ant;Beetle;Butterfly|A spider has eight legs and two body parts.
N|1|Which of these is a mammal?|Dolphin;Shark;Tuna;Octopus|Dolphins breathe air and feed their young milk.
N|1|Which of these is an amphibian?|Frog;Lizard;Snake;Turtle|Amphibians start life in water and later live on land too.
N|1|What covers a bird's body?|Feathers;Scales;Fur;Shell|Only birds have feathers.
N|2|What is the change from tadpole to frog called?|Metamorphosis;Evolution;Hibernation;Migration|Butterflies go through metamorphosis too.
N|3|Which part of a flower makes pollen?|Anther;Petal;Sepal;Root|The anther sits on top of a thin stalk.
N|3|Which plant has the largest single flower?|Rafflesia;Sunflower;Lotus;Giant lily|Rafflesia flowers can be a metre across and smell of rotting meat.
N|1|Which tree gives the sap for a sweet syrup poured on pancakes?|Maple;Oak;Pine;Willow|Its leaf is on the flag of Canada.
N|1|What does a cactus store in its thick stem?|Water;Sand;Honey;Air|This helps it live through long dry spells.
N|2|What do we call a large mass of ice that slowly flows downhill?|Glacier;Iceberg;Avalanche;Tundra|Glaciers carve deep valleys as they move.
N|1|Which of these animals is a marsupial with a pouch?|Kangaroo;Bear;Deer;Fox|Koalas and wombats have pouches too.
N|2|What do we call an animal that is active at night?|Nocturnal;Diurnal;Aquatic;Arboreal|Owls and bats are nocturnal.
N|2|How do bats find their way in the dark?|Echolocation;Moonlight;Smell only;They feel the walls|Bats listen to the echoes of their own squeaks.
N|1|What do caterpillars mostly eat?|Leaves;Insects;Seeds;Nectar|Many eat only the leaves of one kind of plant.
N|3|Which is the only big cat that lives in groups?|Lion;Tiger;Leopard;Jaguar|Other big cats mostly live alone.
N|2|Which part of the plant becomes the fruit?|The flower;The root;The stem;The leaf|After pollination the flower swells into a fruit with seeds.
N|1|What is a group of fish swimming together called?|A school;A pride;A flock;A herd|Fish in a school move as one to stay safe.
N|2|Which animal has the longest pregnancy?|Elephant;Blue whale;Giraffe;Horse|An elephant mother waits nearly two years.
N|3|What is the only continent where no wild snakes live?|Antarctica;Australia;Europe;South America|Its cold is far too harsh for snakes.
N|2|What do we call the place where an animal or plant naturally lives?|Habitat;Hangar;Harbour;Hive|A coral reef is the habitat of many fish.
"""

internal val AtlasScience = """
S|1|Which planet is closest to the Sun?|Mercury;Venus;Mars;Earth|Mercury goes round the Sun in 88 days.
S|1|Which is the largest planet in our solar system?|Jupiter;Saturn;Neptune;Earth|More than a thousand Earths could fit inside Jupiter.
S|1|Which planet is called the red planet?|Mars;Venus;Jupiter;Mercury|Rusty iron in its soil makes Mars look red.
S|1|Which planet is famous for its bright rings?|Saturn;Mars;Mercury;Venus|Its rings are made of ice and rock.
S|1|How many planets are in our solar system?|Eight;Nine;Seven;Ten|Pluto was moved to the dwarf planets in 2006.
S|2|Which is the hottest planet?|Venus;Mercury;Mars;Jupiter|Venus's thick air traps heat like a blanket.
S|1|What is at the centre of our solar system?|The Sun;The Earth;The Moon;Jupiter|All the planets go round the Sun.
S|2|Which star is closest to the Earth?|The Sun;Proxima Centauri;Sirius;The Pole Star|The Sun is a star like those we see at night.
S|1|What is the name of our galaxy?|The Milky Way;Andromeda;The Big Dipper;Orion|It holds hundreds of billions of stars.
S|1|About how long does the Earth take to go round the Sun?|365 days;30 days;24 hours;100 days|An extra day every four years keeps the calendar in step.
S|1|About how long does the Earth take to spin round once?|24 hours;365 days;12 hours;7 days|That spin gives us day and night.
S|1|What makes day and night?|The Earth spinning;The Sun moving round the Earth;The Moon blocking the Sun;Clouds|Half of the Earth faces the Sun at any time.
S|1|What pulls things down to the ground?|Gravity;Magnetism;Friction;Wind|Gravity also keeps the Moon going round the Earth.
S|1|Which scientist wrote laws of motion and gravity, and has a famous apple story?|Isaac Newton;Albert Einstein;Galileo Galilei;Charles Darwin|Newton's laws were published in 1687.
S|1|Which scientist is famous for the theory of relativity?|Albert Einstein;Isaac Newton;Marie Curie;Stephen Hawking|His famous equation is E equals m c squared.
S|1|At what temperature does water boil at sea level?|100 degrees Celsius;50 degrees Celsius;212 degrees Celsius;0 degrees Celsius|Up a high mountain water boils at a lower temperature.
S|1|At what temperature does water freeze?|0 degrees Celsius;10 degrees Celsius;32 degrees Celsius;100 degrees Celsius|On the Fahrenheit scale that is 32 degrees.
S|1|What is the chemical formula for water?|H2O;CO2;O2;NaCl|Each water molecule has two hydrogen atoms and one oxygen atom.
S|1|Which gas do we need to breathe in to live?|Oxygen;Carbon dioxide;Helium;Nitrogen|We breathe out carbon dioxide.
S|2|Which gas makes up most of the air?|Nitrogen;Oxygen;Carbon dioxide;Argon|About 78 percent of the air is nitrogen.
S|1|What is the hardest natural material?|Diamond;Iron;Granite;Glass|Diamonds can only be cut by other diamonds.
S|2|Diamonds are made of which element?|Carbon;Silicon;Gold;Iron|Pencil lead, called graphite, is carbon too.
S|2|About how fast does light travel?|300,000 kilometres a second;300 kilometres a second;3,000 kilometres an hour;Light does not move|Light could go round the Earth over seven times in a second.
S|1|Which travels faster, sound or light?|Light;Sound;They are the same;It depends on the day|That is why we see lightning before we hear thunder.
S|3|What is the unit of electrical resistance?|Ohm;Volt;Watt;Joule|It is named after the scientist Georg Ohm.
S|2|What is the unit of power?|Watt;Newton;Metre;Gram|It is named after the engineer James Watt.
S|2|What is the unit of force?|Newton;Watt;Litre;Kelvin|It is named after Isaac Newton.
S|3|What is the unit of electric current?|Ampere;Ohm;Hertz;Pascal|It is named after Andre-Marie Ampere.
S|1|What does a thermometer measure?|Temperature;Weight;Speed;Time|Doctors use one to check for a fever.
S|2|What does a barometer measure?|Air pressure;Rainfall;Wind speed;Sunlight|Falling pressure can mean a storm is coming.
S|2|What is the centre of an atom called?|Nucleus;Electron;Shell;Cell|The nucleus holds protons and neutrons.
S|2|Which tiny particle in an atom has a negative charge?|Electron;Proton;Neutron;Nucleus|Electrons whizz around the nucleus.
S|3|Which particle in an atom has no electric charge?|Neutron;Proton;Electron;Photon|Neutrons sit in the nucleus with the protons.
S|2|How many bones are in an adult human body?|206;106;306;156|Babies are born with more, which later join together.
S|2|What is the largest organ of the human body?|Skin;Liver;Brain;Lungs|Skin protects us and helps keep us at the right temperature.
S|1|Which organ pumps blood around the body?|Heart;Liver;Stomach;Kidney|A resting heart beats around 60 to 100 times a minute.
S|2|How many chambers does a human heart have?|Four;Two;Three;Six|Two atria on top and two ventricles below.
S|3|Where is the smallest bone in the human body?|In the ear;In the toe;In the finger;In the nose|The stapes is only about 3 millimetres long.
S|2|What is the longest bone in the human body?|Thigh bone;Shin bone;Upper arm bone;Spine|The thigh bone is called the femur.
S|2|Which blood cells help fight germs?|White blood cells;Red blood cells;Platelets;Plasma|White blood cells attack invaders.
S|1|Which organs do we breathe with?|Lungs;Kidneys;Liver;Stomach|Air reaches the lungs through the windpipe.
S|2|How many teeth are in a full adult set?|32;20;28;40|The last four are the wisdom teeth.
S|3|How many baby teeth does a child usually have?|20;32;12;26|They start to fall out at around six years old.
S|2|Which vitamin does our skin make in sunlight?|Vitamin D;Vitamin C;Vitamin A;Vitamin B12|Vitamin D helps keep bones strong.
S|2|Which part of the eye gives it its colour?|Iris;Pupil;Lens;Retina|The pupil is the dark opening in the middle.
S|2|Who discovered penicillin, the first antibiotic?|Alexander Fleming;Louis Pasteur;Edward Jenner;Joseph Lister|He noticed mould killing germs in 1928.
S|1|Which scientist is famous for the theory of evolution?|Charles Darwin;Isaac Newton;Galileo Galilei;Albert Einstein|Darwin studied finches on the Galapagos Islands.
S|2|What do we call a material that lets electricity flow easily?|Conductor;Insulator;Magnet;Battery|Copper is a good conductor.
S|2|What do we call a material that stops electricity flowing?|Insulator;Conductor;Circuit;Fuse|Plastic and rubber are good insulators.
S|2|Which metal is a liquid at room temperature?|Mercury;Iron;Gold;Silver|It was once used in thermometers.
S|1|Which metal does a magnet pull?|Iron;Gold;Copper;Aluminium|Nickel and cobalt are magnetic too.
S|3|Which three colours of light mix to make the colours on a screen?|Red, green and blue;Red, yellow and blue;Cyan, magenta and yellow;Black, white and grey|Tiny red, green and blue dots blend in our eyes.
S|2|At what temperature on the Fahrenheit scale does water freeze?|32 degrees;0 degrees;100 degrees;212 degrees|Water boils at 212 degrees Fahrenheit.
S|1|Which light gas makes party balloons float?|Helium;Oxygen;Carbon dioxide;Nitrogen|Helium is lighter than air.
S|2|Which gas is the Sun mostly made of?|Hydrogen;Oxygen;Helium;Nitrogen|The Sun turns hydrogen into helium deep inside.
S|2|What do we call water vapour turning back into liquid?|Condensation;Evaporation;Melting;Freezing|Drops on a cold window are condensation.
S|1|What do we call a liquid turning into a gas as it warms?|Evaporation;Condensation;Freezing;Melting|Puddles dry up by evaporation.
S|3|What do we call a solid turning straight into a gas?|Sublimation;Evaporation;Condensation;Melting|Dry ice does this at room temperature.
S|2|What do we call animals without a backbone?|Invertebrates;Vertebrates;Mammals;Reptiles|Insects, worms and jellyfish are invertebrates.
S|2|Which space telescope was launched in 1990 and named after an astronomer?|Hubble;Galileo;Kepler;Newton|Hubble orbits the Earth above the air.
S|2|What was the first satellite sent into space, in 1957?|Sputnik 1;Apollo 11;Voyager 1;Hubble|It beeped as it went round the Earth.
S|2|Who was the first person to travel into space?|Yuri Gagarin;Neil Armstrong;Buzz Aldrin;John Glenn|He orbited the Earth in 1961.
S|2|Which planet has a giant storm called the Great Red Spot?|Jupiter;Saturn;Mars;Neptune|The storm is bigger than the Earth.
S|3|Which planet spins lying on its side?|Uranus;Neptune;Saturn;Venus|It may have been knocked over long ago.
S|2|Which planet is the farthest from the Sun?|Neptune;Uranus;Saturn;Pluto|Neptune takes about 165 years to go round the Sun.
S|2|What is Pluto now called?|A dwarf planet;A moon;A comet;A star|It was called a planet until 2006.
S|3|About how long does sunlight take to reach the Earth?|8 minutes;8 seconds;8 hours;8 days|The Sun is about 150 million kilometres away.
S|3|Which way does a comet's tail point?|Away from the Sun;Towards the Sun;Always down;Towards the Earth|The Sun's light and wind push the tail away.
S|2|About how long does the Moon take to go through all its phases?|About a month;About a week;About a year;About a day|From one full moon to the next is about 29 and a half days.
S|2|What is a shooting star really?|A rock burning up in the air;A falling star;A comet's tail;A plane's light|These rocks are called meteors.
S|2|What does a light year measure?|Distance;Time;Brightness;Weight|It is how far light goes in a year.
S|2|What is a pH of 7?|Neutral;Very acidic;Very alkaline;Salty|Pure water has a pH of 7.
S|1|Is lemon juice an acid or an alkali?|An acid;An alkali;Neither;Both|Acids taste sour.
S|2|Which organs clean the blood and make urine?|Kidneys;Lungs;Heart;Liver|Most people have two kidneys.
S|1|Which organ controls the whole body?|Brain;Heart;Stomach;Skin|The brain sends messages along nerves.
S|2|Which blood vessels carry blood away from the heart?|Arteries;Veins;Capillaries;Nerves|Veins carry blood back to the heart.
S|2|What do red blood cells carry around the body?|Oxygen;Sugar only;Sound;Light|Iron in red blood cells holds the oxygen.
S|2|A see-saw is an example of which simple machine?|Lever;Pulley;Wheel and axle;Screw|A lever turns on a point called the pivot.
S|2|Through which of these can sound not travel?|Empty space;Water;Air;Steel|Sound needs something to travel through.
S|3|What is the study of earthquakes called?|Seismology;Geology of stars;Meteorology;Ecology|Seismographs record the shaking.
S|3|Who said that the Earth goes round the Sun, in a book of 1543?|Copernicus;Ptolemy;Aristotle;Newton|Before that most people thought the Sun went round the Earth.
S|2|Who used a telescope to discover four moons of Jupiter?|Galileo Galilei;Isaac Newton;Edwin Hubble;Johannes Kepler|He saw them in 1610.
S|3|Which planet is closest in size to the Earth?|Venus;Mars;Mercury;Uranus|Venus is sometimes called Earth's twin.
S|1|What is the force that slows things that slide over each other?|Friction;Gravity;Magnetism;Lift|Rough surfaces have more friction.
S|2|What is measured in decibels?|How loud a sound is;How hot it is;How heavy it is;How bright it is|A whisper is about 30 decibels.
S|3|Who made the first periodic table of the elements, in 1869?|Dmitri Mendeleev;Marie Curie;John Dalton;Ernest Rutherford|He left gaps for elements not yet found.
S|2|Rust forms when iron meets water and which gas?|Oxygen;Nitrogen;Helium;Hydrogen|Paint keeps air and water away from iron.
S|2|Which part of a cell holds most of its DNA?|Nucleus;Wall;Membrane;Vacuole|DNA carries the instructions for life.
S|1|What do we call a picture of the bones inside the body?|An X-ray;A thermometer;A microscope slide;A sonar|X-rays pass through soft parts but not bone.
S|2|What do we call the path a planet takes round the Sun?|Orbit;Axis;Equator;Eclipse|Most orbits are slightly oval.
S|2|What happens in a solar eclipse?|The Moon blocks the Sun;The Earth blocks the Moon;The Sun goes out;Clouds hide the Sun|Never look at the Sun directly, even then.
S|1|Which shape is a ball?|Sphere;Cube;Cone;Pyramid|Planets are almost spheres.
S|2|How many sides does a hexagon have?|Six;Five;Eight;Seven|Honeycomb cells are hexagons.
S|3|What is the square root of 144?|12;14;16;24|12 times 12 is 144.
S|2|How many degrees are in a right angle?|90;45;180;360|Four right angles make a full turn.
S|3|How many degrees do the angles of a triangle add up to?|180;360;90;270|This is true for every flat triangle.
S|2|What is a number that can only be divided by 1 and itself?|A prime number;An even number;A square number;A fraction|2, 3, 5, 7 and 11 are primes.
S|1|What do we call the instrument used to look at very tiny things?|Microscope;Telescope;Periscope;Stethoscope|A telescope is for things far away.
"""

internal val AtlasHistory = """
H|1|Who was the first person to walk on the Moon?|Neil Armstrong;Buzz Aldrin;Yuri Gagarin;Michael Collins|Armstrong stepped onto the Moon in July 1969.
H|1|In which year did people first land on the Moon?|1969;1959;1979;1989|The mission was called Apollo 11.
H|2|Who was the first woman to fly alone across the Atlantic?|Amelia Earhart;Amy Johnson;Bessie Coleman;Valentina Tereshkova|She made the flight in 1932.
H|2|In which year did the Wright brothers make the first powered aeroplane flight?|1903;1893;1913;1923|The first flight lasted just 12 seconds.
H|1|In which year did the Titanic sink?|1912;1905;1920;1898|It sank on its first voyage.
H|1|What did the Titanic hit before it sank?|An iceberg;A rock;Another ship;A whale|It struck the iceberg in the North Atlantic.
H|1|In which year did the Second World War end?|1945;1918;1939;1950|It ended in Europe in May and in Asia in September.
H|2|In which year did the First World War begin?|1914;1918;1939;1905|It lasted until 1918.
H|1|In which year did the Second World War begin?|1939;1914;1945;1929|It began when Germany invaded Poland.
H|2|In which year did the Berlin Wall fall?|1989;1961;1975;1991|Germany was united again the next year.
H|1|Who painted the Mona Lisa?|Leonardo da Vinci;Michelangelo;Raphael;Vincent van Gogh|It hangs in the Louvre in Paris.
H|2|Who painted the ceiling of the Sistine Chapel?|Michelangelo;Leonardo da Vinci;Rembrandt;Botticelli|He worked on it from 1508 to 1512.
H|1|Who painted The Starry Night?|Vincent van Gogh;Claude Monet;Pablo Picasso;Salvador Dali|He painted it in 1889.
H|1|Who wrote the play Romeo and Juliet?|William Shakespeare;Charles Dickens;Jane Austen;Homer|Shakespeare wrote nearly forty plays.
H|1|Who built the great pyramids at Giza?|The ancient Egyptians;The Romans;The Greeks;The Vikings|The Great Pyramid is about 4,500 years old.
H|1|Who was the king of the gods in ancient Greek stories?|Zeus;Apollo;Poseidon;Hermes|Zeus was said to live on Mount Olympus.
H|2|What did the Romans call the king of their gods?|Jupiter;Mars;Neptune;Mercury|Many planets are named after Roman gods.
H|2|Who was the first Roman emperor?|Augustus;Julius Caesar;Nero;Constantine|He ruled from 27 BC.
H|3|In which year was Julius Caesar killed?|44 BC;100 BC;AD 14;AD 79|He was stabbed on the Ides of March.
H|1|In which country did the ancient Olympic Games begin?|Greece;Italy;Egypt;Turkey|They were held at Olympia for over a thousand years.
H|1|Who sailed across the Atlantic to the Americas in 1492?|Christopher Columbus;Vasco da Gama;James Cook;Marco Polo|He was looking for a way to Asia.
H|2|Whose expedition was the first to sail all the way round the world?|Ferdinand Magellan;Francis Drake;James Cook;Zheng He|Magellan died on the way; his crew finished in 1522.
H|1|Who was the first President of the United States?|George Washington;Abraham Lincoln;Thomas Jefferson;John Adams|He took office in 1789.
H|1|In which year was the United States Declaration of Independence signed?|1776;1789;1812;1066|It is celebrated every year on the Fourth of July.
H|2|Which Roman wall runs across the north of England?|Hadrian's Wall;Antonine Wall;Offa's Dyke;The Great Wall|It was begun in AD 122.
H|2|In which year was the Battle of Hastings?|1066;1215;1415;1588|It changed who ruled England.
H|2|Who won the Battle of Hastings?|William of Normandy;Harold Godwinson;Alfred the Great;Richard the Lionheart|He became known as William the Conqueror.
H|3|In which year was Magna Carta sealed?|1215;1066;1415;1666|It limited the power of the king of England.
H|2|In which century did Queen Victoria reign?|The 19th;The 17th;The 18th;The 20th|She reigned from 1837 to 1901.
H|1|Who was Britain's prime minister for most of the Second World War?|Winston Churchill;Neville Chamberlain;Clement Attlee;Margaret Thatcher|He was famous for his speeches.
H|1|Who led India's peaceful struggle for independence?|Mahatma Gandhi;Jawaharlal Nehru;Indira Gandhi;Subhas Bose|India became independent in 1947.
H|2|In which year did Nelson Mandela become President of South Africa?|1994;1990;1984;2000|He had spent 27 years in prison.
H|1|What is the most famous line of Martin Luther King's 1963 speech?|I have a dream;We shall fight on the beaches;Ask not what your country can do;One small step for man|He spoke in Washington to over 200,000 people.
H|1|Which empire was founded by Genghis Khan?|The Mongol Empire;The Roman Empire;The Ottoman Empire;The Inca Empire|It became the largest joined land empire in history.
H|2|Which of the Seven Wonders of the Ancient World still stands?|The Great Pyramid of Giza;The Colossus of Rhodes;The Lighthouse of Alexandria;The Hanging Gardens of Babylon|It is the oldest of the seven.
H|2|Who made the first European printing press with movable type, around 1440?|Johannes Gutenberg;William Caxton;Leonardo da Vinci;Martin Luther|His press made books far cheaper.
H|1|Who is usually credited with inventing the telephone?|Alexander Graham Bell;Thomas Edison;Nikola Tesla;Guglielmo Marconi|He was granted a patent in 1876.
H|2|Who was the first woman to win a Nobel Prize?|Marie Curie;Florence Nightingale;Ada Lovelace;Rosalind Franklin|She won two, in physics and in chemistry.
H|2|What did Marie Curie study?|Radioactivity;Electricity;Germs;Plants|She discovered the elements polonium and radium.
H|2|Which ship carried the Pilgrims to America in 1620?|The Mayflower;The Endeavour;The Santa Maria;The Beagle|They landed at Plymouth in Massachusetts.
H|1|Which Roman town was buried when Mount Vesuvius erupted in AD 79?|Pompeii;Rome;Venice;Florence|The ash kept the town in place for centuries.
H|1|Which country gave the Statue of Liberty to the United States?|France;Britain;Spain;Italy|It was a gift of friendship.
H|3|Which great thinker was the teacher of Alexander the Great?|Aristotle;Plato;Socrates;Pythagoras|Aristotle wrote about nearly every subject.
H|2|Alexander the Great was king of which land?|Macedon;Persia;Egypt;Sparta|His empire reached from Greece to India.
H|1|Which country did Cleopatra rule?|Egypt;Greece;Rome;Persia|She was the last active ruler of the Ptolemaic kingdom.
H|2|In which mountains did the Inca Empire grow?|Andes;Alps;Atlas;Himalayas|Its capital was Cusco.
H|3|What was the name of the great Aztec capital?|Tenochtitlan;Cusco;Chichen Itza;Teotihuacan|Mexico City stands on the same place today.
H|2|In which part of the world did the Maya build their cities?|Central America;South Africa;Southern Europe;East Asia|Their cities had tall stepped pyramids.
H|2|Who led the first expedition to reach the South Pole?|Roald Amundsen;Robert Scott;Ernest Shackleton;Edmund Hillary|His team got there in December 1911.
H|1|Who were the first two people to reach the top of Mount Everest?|Edmund Hillary and Tenzing Norgay;Neil Armstrong and Buzz Aldrin;Lewis and Clark;Amundsen and Scott|They reached the top in 1953.
H|3|The Terracotta Army was made for which Chinese emperor?|Qin Shi Huang;Kublai Khan;Confucius;Sun Yat-sen|Thousands of clay soldiers guard his tomb.
H|1|What was the old trade route linking China and Europe called?|The Silk Road;The Spice Lane;The Amber Path;The Tea Track|Silk, spices and ideas travelled along it.
H|1|Where did the Vikings come from?|Scandinavia;Italy;Spain;Greece|They sailed from what is now Norway, Sweden and Denmark.
H|3|Which Viking explorer reached North America around the year 1000?|Leif Erikson;Erik the Red;Harald Hardrada;Ragnar Lodbrok|He landed in a place the Vikings called Vinland.
H|1|Which legendary king had the Knights of the Round Table?|King Arthur;King Alfred;King Henry;King Richard|His sword was called Excalibur.
H|2|Who wrote the novel Pride and Prejudice?|Jane Austen;Charlotte Bronte;Mary Shelley;George Eliot|It was published in 1813.
H|2|Who wrote the novel Oliver Twist?|Charles Dickens;Mark Twain;Thomas Hardy;Lewis Carroll|Dickens often wrote about the poor of London.
H|2|Which great composer kept writing music after he went deaf?|Ludwig van Beethoven;Wolfgang Amadeus Mozart;Johann Sebastian Bach;Frederic Chopin|His Ninth Symphony was written when he could not hear.
H|2|Which composer from Salzburg wrote music as a small child?|Wolfgang Amadeus Mozart;Ludwig van Beethoven;Franz Schubert;George Frideric Handel|He composed his first pieces at about five.
H|2|In which year did the French Revolution begin?|1789;1776;1815;1848|It began with the storming of the Bastille.
H|2|Which Paris fortress was stormed at the start of the French Revolution?|The Bastille;The Louvre;Versailles;Notre-Dame|14 July is now a national holiday in France.
H|2|At which battle was Napoleon finally beaten in 1815?|Waterloo;Trafalgar;Austerlitz;Hastings|Waterloo is in what is now Belgium.
H|3|On which island was Napoleon born?|Corsica;Sicily;Elba;Sardinia|He was later exiled to Elba and then Saint Helena.
H|2|In which country did the Industrial Revolution begin?|Great Britain;France;United States;Germany|Steam power changed how goods were made.
H|3|Which family of engineers built the famous steam locomotive called Rocket?|The Stephensons;The Brunels;The Watts;The Trevithicks|George Stephenson and his son Robert built it; it won a trial of engines in 1829.
H|3|In which year were the first modern Olympic Games held?|1896;1900;1908;1924|They were held in Athens.
H|1|The Cold War was mainly between the United States and which country?|The Soviet Union;China;Germany;Japan|It lasted from the late 1940s until 1991.
H|2|Which country launched the first satellite into space?|The Soviet Union;The United States;Britain;France|It was called Sputnik 1.
H|2|What helped people learn to read Egyptian hieroglyphs?|The Rosetta Stone;The Dead Sea Scrolls;The Magna Carta;The Book of Kells|It has the same text in three scripts.
H|3|Who found the tomb of Tutankhamun in 1922?|Howard Carter;Indiana Jones;Flinders Petrie;Lord Byron|The tomb was full of golden treasures.
H|1|Which queen reigned over the United Kingdom for 70 years?|Elizabeth II;Victoria;Elizabeth I;Anne|She reigned from 1952 to 2022.
H|2|What was the name of Shakespeare's theatre in London?|The Globe;The Rose;The Old Vic;The Palladium|A copy of it stands by the Thames today.
H|2|Which people built Machu Picchu?|The Inca;The Aztecs;The Maya;The Olmecs|It was built in the 1400s.
H|2|Who painted The Last Supper?|Leonardo da Vinci;Michelangelo;Titian;Caravaggio|It is painted on a wall in Milan.
H|2|Who invented the World Wide Web?|Tim Berners-Lee;Alan Turing;Charles Babbage;Ada Lovelace|He proposed it in 1989.
H|1|Which brothers made the first powered aeroplane flight?|The Wright brothers;The Grimm brothers;The Lumiere brothers;The Montgolfier brothers|The Montgolfiers flew hot air balloons in 1783.
H|2|Which British prime minister was called the Iron Lady?|Margaret Thatcher;Theresa May;Queen Victoria;Indira Gandhi|She was prime minister from 1979 to 1990.
H|1|From which country did the samurai warriors come?|Japan;China;Korea;Mongolia|Samurai followed a strict code of honour.
H|3|What was the capital of the Ottoman Empire for most of its history?|Constantinople;Baghdad;Cairo;Damascus|The Ottomans took the city in 1453.
H|1|In which country is Stonehenge?|England;Ireland;France;Scotland|It was built in stages over about 1,500 years.
H|1|In which city is the Parthenon?|Athens;Rome;Istanbul;Sparta|It was a temple to the goddess Athena.
H|2|In which country is Petra, the city carved into rose-red rock?|Jordan;Egypt;Morocco;Greece|It was built by the Nabataeans.
H|2|In which country is the great temple of Angkor Wat?|Cambodia;Thailand;Vietnam;India|It is the largest religious building in the world.
H|3|Which wonder of the ancient world was said to be in Babylon?|The Hanging Gardens;The Colossus;The Lighthouse;The Mausoleum|No trace of the gardens has ever been found.
H|1|Who was the young pharaoh whose golden mask is world famous?|Tutankhamun;Ramesses II;Cleopatra;Khufu|He became king at about nine years old.
H|1|Who was President of the United States during its Civil War?|Abraham Lincoln;George Washington;Theodore Roosevelt;John Kennedy|The war lasted from 1861 to 1865.
H|1|For which country did Joan of Arc fight?|France;England;Spain;Italy|She led French soldiers as a teenager.
H|2|The Hundred Years War was fought between England and which country?|France;Spain;Scotland;Holland|It actually lasted 116 years.
H|2|Who invented a code of dots and dashes for the telegraph?|Samuel Morse;Thomas Edison;Louis Braille;Alexander Bell|SOS is three dots, three dashes, three dots.
H|2|Which explorer mapped the east coast of Australia in 1770?|James Cook;Abel Tasman;Matthew Flinders;Walter Raleigh|His ship was called the Endeavour.
H|2|Who led the Soviet Union during the Second World War?|Joseph Stalin;Vladimir Lenin;Nikita Khrushchev;Leon Trotsky|He ruled from the 1920s until 1953.
H|3|In which year did the Channel Tunnel open?|1994;1984;2004;1974|It links England and France under the sea.
H|3|In which year did euro notes and coins come into use?|2002;1992;1999;2008|Twelve countries began using them at once.
H|1|Which nurse was called the Lady with the Lamp?|Florence Nightingale;Mary Seacole;Edith Cavell;Clara Barton|She cared for soldiers in the Crimean War.
H|2|What did the Romans call London?|Londinium;Eboracum;Aquae Sulis;Camulodunum|They founded it around AD 47.
H|3|Which Mughal emperor built the Taj Mahal?|Shah Jahan;Akbar;Babur;Aurangzeb|He built it in memory of his wife.
H|2|Who was the first person to sail alone around the world?|Joshua Slocum;Francis Chichester;Ellen MacArthur;James Cook|He finished his voyage in 1898.
H|1|What did the ancient Egyptians build to bury their kings?|Pyramids;Castles;Lighthouses;Bridges|Later kings were buried in the Valley of the Kings.
H|2|Which language did the ancient Romans speak?|Latin;Greek;Italian;Spanish|Many English words come from Latin.
H|2|Who was the first woman to travel into space?|Valentina Tereshkova;Sally Ride;Mae Jemison;Helen Sharman|She flew in 1963.
H|3|Which great library of the ancient world stood in Egypt?|The Library of Alexandria;The Library of Rome;The Library of Athens;The Library of Troy|It held many thousands of scrolls.
H|2|What did Louis Braille invent?|A way of reading by touch;The bicycle;A sewing machine;A camera|He lost his sight as a small boy.
H|1|What were knights' homes with thick walls and towers called?|Castles;Temples;Igloos;Pyramids|Many had a moat and a drawbridge.
H|3|Who was the first emperor of a united China?|Qin Shi Huang;Kublai Khan;Puyi;Liu Bang|China is said to take its name from his Qin dynasty.
"""

/** Countries with an unarguable capital: name, capital, continent (- for one on two continents), how well known (1 to 3), and where the capital lies (latitude, longitude). */
internal val AtlasCapitals = """
France|Paris|Europe|1|48.9|2.4
Germany|Berlin|Europe|1|52.5|13.4
Italy|Rome|Europe|1|41.9|12.5
Spain|Madrid|Europe|1|40.4|-3.7
Portugal|Lisbon|Europe|1|38.7|-9.1
United Kingdom|London|Europe|1|51.5|-0.1
Ireland|Dublin|Europe|1|53.3|-6.3
Greece|Athens|Europe|1|38.0|23.7
Belgium|Brussels|Europe|2|50.8|4.4
Austria|Vienna|Europe|1|48.2|16.4
Poland|Warsaw|Europe|2|52.2|21.0
Czechia|Prague|Europe|2|50.1|14.4
Hungary|Budapest|Europe|2|47.5|19.0
Romania|Bucharest|Europe|2|44.4|26.1
Bulgaria|Sofia|Europe|3|42.7|23.3
Sweden|Stockholm|Europe|1|59.3|18.1
Norway|Oslo|Europe|1|59.9|10.8
Denmark|Copenhagen|Europe|1|55.7|12.6
Finland|Helsinki|Europe|2|60.2|24.9
Iceland|Reykjavik|Europe|2|64.1|-21.9
Ukraine|Kyiv|Europe|2|50.5|30.5
Croatia|Zagreb|Europe|3|45.8|16.0
Serbia|Belgrade|Europe|3|44.8|20.5
Slovakia|Bratislava|Europe|3|48.1|17.1
Slovenia|Ljubljana|Europe|3|46.1|14.5
Estonia|Tallinn|Europe|3|59.4|24.8
Latvia|Riga|Europe|3|56.9|24.1
Lithuania|Vilnius|Europe|3|54.7|25.3
Albania|Tirana|Europe|3|41.3|19.8
Malta|Valletta|Europe|3|35.9|14.5
Russia|Moscow|-|1|55.8|37.6
Japan|Tokyo|Asia|1|35.7|139.7
China|Beijing|Asia|1|39.9|116.4
India|New Delhi|Asia|1|28.6|77.2
South Korea|Seoul|Asia|1|37.6|127.0
Thailand|Bangkok|Asia|1|13.8|100.5
Vietnam|Hanoi|Asia|2|21.0|105.8
Philippines|Manila|Asia|2|14.6|121.0
Malaysia|Kuala Lumpur|Asia|2|3.1|101.7
Pakistan|Islamabad|Asia|2|33.7|73.1
Bangladesh|Dhaka|Asia|2|23.8|90.4
Nepal|Kathmandu|Asia|2|27.7|85.3
Afghanistan|Kabul|Asia|3|34.5|69.2
Iran|Tehran|Asia|2|35.7|51.4
Iraq|Baghdad|Asia|2|33.3|44.4
Saudi Arabia|Riyadh|Asia|2|24.7|46.7
Turkey|Ankara|-|2|39.9|32.9
Mongolia|Ulaanbaatar|Asia|3|47.9|106.9
Kazakhstan|Astana|-|3|51.2|71.4
Laos|Vientiane|Asia|3|18.0|102.6
Cambodia|Phnom Penh|Asia|3|11.6|104.9
Qatar|Doha|Asia|3|25.3|51.5
Jordan|Amman|Asia|3|31.9|35.9
Syria|Damascus|Asia|3|33.5|36.3
Lebanon|Beirut|Asia|3|33.9|35.5
Uzbekistan|Tashkent|Asia|3|41.3|69.2
North Korea|Pyongyang|Asia|3|39.0|125.8
Bhutan|Thimphu|Asia|3|27.5|89.6
Oman|Muscat|Asia|3|23.6|58.4
United Arab Emirates|Abu Dhabi|Asia|2|24.5|54.4
Egypt|Cairo|Africa|1|30.0|31.2
Kenya|Nairobi|Africa|2|-1.3|36.8
Nigeria|Abuja|Africa|2|9.1|7.5
Ghana|Accra|Africa|2|5.6|-0.2
Ethiopia|Addis Ababa|Africa|2|9.0|38.7
Morocco|Rabat|Africa|3|34.0|-6.8
Algeria|Algiers|Africa|3|36.8|3.1
Tunisia|Tunis|Africa|3|36.8|10.2
Senegal|Dakar|Africa|3|14.7|-17.4
Uganda|Kampala|Africa|3|0.3|32.6
Zimbabwe|Harare|Africa|3|-17.8|31.0
Zambia|Lusaka|Africa|3|-15.4|28.3
Angola|Luanda|Africa|3|-8.8|13.2
Mali|Bamako|Africa|3|12.6|-8.0
Sudan|Khartoum|Africa|3|15.6|32.5
Madagascar|Antananarivo|Africa|3|-18.9|47.5
Mozambique|Maputo|Africa|3|-26.0|32.6
Rwanda|Kigali|Africa|3|-1.9|30.1
Cameroon|Yaounde|Africa|3|3.9|11.5
Somalia|Mogadishu|Africa|3|2.0|45.3
Libya|Tripoli|Africa|3|32.9|13.2
Botswana|Gaborone|Africa|3|-24.7|25.9
Namibia|Windhoek|Africa|3|-22.6|17.1
United States|Washington, D.C.|North America|1|38.9|-77.0
Canada|Ottawa|North America|1|45.4|-75.7
Mexico|Mexico City|North America|1|19.4|-99.1
Cuba|Havana|North America|2|23.1|-82.4
Jamaica|Kingston|North America|2|18.0|-76.8
Costa Rica|San Jose|North America|3|9.9|-84.1
Honduras|Tegucigalpa|North America|3|14.1|-87.2
Nicaragua|Managua|North America|3|12.1|-86.3
Haiti|Port-au-Prince|North America|3|18.5|-72.3
Dominican Republic|Santo Domingo|North America|3|18.5|-69.9
Bahamas|Nassau|North America|3|25.0|-77.3
Brazil|Brasilia|South America|2|-15.8|-47.9
Argentina|Buenos Aires|South America|1|-34.6|-58.4
Peru|Lima|South America|2|-12.0|-77.0
Chile|Santiago|South America|2|-33.4|-70.7
Colombia|Bogota|South America|2|4.7|-74.1
Venezuela|Caracas|South America|2|10.5|-66.9
Ecuador|Quito|South America|3|-0.2|-78.5
Uruguay|Montevideo|South America|3|-34.9|-56.2
Paraguay|Asuncion|South America|3|-25.3|-57.6
Guyana|Georgetown|South America|3|6.8|-58.2
Suriname|Paramaribo|South America|3|5.9|-55.2
Australia|Canberra|Oceania|2|-35.3|149.1
New Zealand|Wellington|Oceania|2|-41.3|174.8
Fiji|Suva|Oceania|3|-18.1|178.4
Papua New Guinea|Port Moresby|Oceania|3|-9.4|147.2
Samoa|Apia|Oceania|3|-13.8|-171.8
"""

/** Chemical elements: name, symbol, how well known (1 to 3). */
internal val AtlasElements = """
Hydrogen|H|1
Helium|He|1
Carbon|C|1
Nitrogen|N|2
Oxygen|O|1
Sodium|Na|2
Potassium|K|2
Iron|Fe|2
Gold|Au|2
Silver|Ag|2
Copper|Cu|2
Lead|Pb|3
Mercury|Hg|3
Tin|Sn|3
Zinc|Zn|2
Calcium|Ca|2
Magnesium|Mg|2
Chlorine|Cl|2
Sulfur|S|2
Phosphorus|P|3
Aluminium|Al|2
Silicon|Si|2
Uranium|U|3
Neon|Ne|2
Tungsten|W|3
Platinum|Pt|3
Nickel|Ni|3
"""
