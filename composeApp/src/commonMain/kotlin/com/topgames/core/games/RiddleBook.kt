package com.topgames.core.games

// The written riddles of Brain Riddles, all made for this game. One riddle a line:
//   tier | question | right answer ; three wrong answers | one-sentence hint | why the answer is right
// Tier 1 is gentle, 2 needs a second look, 3 is sly. Keep '|' and ';' out of the words.

internal val RiddleBookEasy = """
1|A shepherd had 9 goats. All but 4 wandered off. How many goats stayed?|4;5;9;0|Read the words 'all but 4' slowly.|All but 4 left, so 4 goats stayed behind.
1|Which is heavier, a kilo of feathers or a kilo of bricks?|They weigh the same;The bricks;The feathers;It depends on the wind|Look at the amount, not the stuff.|A kilo is a kilo, whatever it is made of.
1|How many months of the year have 28 days?|All 12;Only 1;2;6|Every month reaches its 28th day.|Each month has at least 28 days, so all 12 do.
1|What has to be broken before you can use it?|An egg;A promise;A window;A pencil|Think of breakfast.|You crack an egg before you can cook it.
1|In a race you overtake the runner in second place. Where are you now?|Second;First;Third;Last|You took their place, not the leader's.|You moved into the place they had, which was second.
1|What goes up every year and never comes down?|Your age;A balloon;A kite;The tide|It goes up on your birthday.|Age only ever rises.
1|What has hands and a face but cannot smile or wave?|A clock;A doll;A statue;A glove|It tells you something all day long.|A clock has a face and hands that point at the time.
1|What gets wetter the more it dries?|A towel;A sponge;A cloud;A river|You reach for it after a bath.|A towel soaks up the water as it dries you.
1|The more you take, the more you leave behind. What are they?|Footsteps;Biscuits;Photos;Breaths|Walk across wet sand.|Every step you take leaves a footprint behind.
1|What has a neck but no head?|A bottle;A giraffe;A swan;A guitar player|It often holds a drink.|A bottle has a neck and a cap, never a head.
1|What can you catch but never throw?|A cold;A ball;A fish;A bus|You might sneeze after.|You catch a cold, but nobody can throw one.
1|What has many keys but cannot open a single door?|A piano;A janitor;A locksmith;A treasure chest|It makes music.|A piano has black and white keys that play notes.
1|What runs all day but never walks, and has a bed but never sleeps?|A river;A dog;A train;A nurse|It flows to the sea.|A river runs and has a river bed.
1|What has one eye but cannot see?|A needle;A pirate;A parrot;A potato|You thread it.|A needle has an eye for the thread.
1|What belongs to you, yet other people use it more than you do?|Your name;Your bike;Your phone;Your shoes|People call you by it.|Others say your name far more often than you do.
1|What has legs but cannot walk?|A table;A spider;A runner;A frog|You eat at it.|A table stands on legs but goes nowhere.
1|What is full of holes but still holds water?|A sponge;A bucket;A sieve;A net|You wash up with it.|A sponge is all holes yet it holds water.
1|A rooster lays an egg on the very top of a pointed roof. Which side does it roll down?|Neither, roosters do not lay eggs;The left;The right;It stays on top|Who lays eggs on a farm?|Only hens lay eggs, never roosters.
1|What can travel around the world while staying in one corner?|A stamp;A spider;A map;A clock|Look at an envelope.|A stamp sits in the corner of a letter that goes anywhere.
1|What has a thumb and four fingers but is not alive?|A glove;A hand;A puppet;A starfish|You wear it in winter.|A glove has room for a thumb and four fingers.
1|What word is always spelled wrong in a dictionary?|Wrong;Dictionary;Spelling;Always|Read the question very plainly.|The word 'wrong' is spelled W R O N G, every time.
1|What can you hold without ever touching it?|Your breath;A cup;A pen;A hand|Try it under water.|You hold your breath, but you cannot touch it.
1|What goes down but never goes up?|Rain;A lift;A ball;A kite|Look at the sky on a grey day.|Rain falls but never falls upwards.
1|What has a head and a tail but no body?|A coin;A snake;A cat;A dog|Toss it to choose.|A coin has heads on one side and tails on the other.
1|What gets bigger the more you take away from it?|A hole;A pile;A cake;A debt|Dig in the garden.|The more earth you take away, the bigger the hole.
1|Which room has no doors and no windows?|A mushroom;A ballroom;A classroom;A bedroom|It grows in the woods.|A mushroom is a room by name only.
1|What has teeth but never bites?|A comb;A shark;A dog;A dragon|It tidies your hair.|A comb has a row of teeth for your hair.
1|What can fill a room but takes up no space?|Light;Water;Air;Furniture|Flip a switch.|Light fills a room without taking any room.
1|What kind of band never plays any music?|A rubber band;A brass band;A rock band;A boy band|It holds things together.|A rubber band stretches but never sings.
1|What starts with T, ends with T and has T in it?|A teapot;A tent;A toast;A tablet|Think of what is inside.|A teapot starts and ends with T and holds tea.
1|Forward I am heavy, backward I am not. What am I?|Ton;Tin;Rock;Load|Spell it the other way round.|Ton backwards is 'not'.
1|What has words but never speaks?|A book;A parrot;A radio;A teacher|You read it.|A book is full of words but silent.
1|What has four wheels and flies?|A rubbish lorry;A plane;A bird;A kite|Flies can be insects.|A rubbish lorry has four wheels and plenty of flies.
1|What has a ring but no finger?|A telephone;A bride;A sock;A window|It rang a lot before texts.|A telephone rings without any finger.
1|What do you throw out when you want to use it, and take in when you are done?|An anchor;A ball;A net;A coat|It is on a boat.|You throw an anchor out to stop and pull it in to leave.
1|Mia's mother has three daughters: Spring, Summer and who?|Mia;Autumn;Winter;April|Read the first two words again.|The mother is Mia's mother, so the third daughter is Mia.
1|What has a bottom at the top?|Your legs;A boat;A ladder;A cup|Look at yourself.|Your legs have your bottom at their top.
1|What has one foot but no legs?|A snail;A ruler;A bed;A shoe|It carries its house.|A snail glides on one big foot.
1|What can you serve but never eat?|A tennis ball;A cake;Soup;Tea|Think of a racket.|In tennis you serve the ball, not a meal.
1|What has cities but no houses, forests but no trees and water but no fish?|A map;A desert;A dream;A globe of snow|You might fold it.|A map shows all of those, but only as drawings.
1|What is always in front of you but cannot be seen?|The future;Your nose;The air;Your shadow|It has not happened yet.|The future is ahead of you and still unseen.
1|What is so fragile that saying its name breaks it?|Silence;Glass;An egg;A promise|Think of a quiet room.|Say 'silence' and it is gone.
1|Which is bigger, half a pizza or two quarters of the same pizza?|They are the same;Half a pizza;Two quarters;It depends on the topping|Add the quarters.|Two quarters make one half.
1|A girl fell off a six metre ladder but was not hurt. How?|She fell off the bottom rung;She landed on a bed;She was a cat;She was dreaming|How high was she standing?|She was on the lowest rung, so the fall was tiny.
1|How many letters are in 'the alphabet'?|11;26;24;12|Count the letters in the words themselves.|T H E A L P H A B E T has 11 letters.
1|What can you keep after giving it to someone?|Your word;A gift;A coin;A sweet|Make a promise.|When you give your word you still keep it.
1|What gets sharper the more you use it?|Your brain;A knife;A pencil;A saw|You are using it now.|A mind gets keener with practice.
1|What has a spine but no bones?|A book;A cactus;A fish;A snake|It stands on a shelf.|The spine of a book holds its pages.
1|Which month has the fewest days in it?|February;April;June;December|It is sometimes 28 days long.|February has 28 days, or 29 in a leap year.
1|If you drop a yellow hat into the Red Sea, what does it become?|Wet;Red;Orange;Lost|Do not think about colours.|Anything dropped in the sea just gets wet.
1|What goes through a door but never goes in or out?|A keyhole;A cat;The wind;A key|It is part of the door itself.|A keyhole passes through the door and stays there.
1|What can point in every direction but cannot reach the place it points to?|A signpost;A finger;A compass;An arrow|You find it at a crossroads.|A signpost points the way but never moves.
1|What has stripes and goes through the street but is not an animal?|A zebra crossing;A tiger;A bee;A sweater|You wait for the cars to stop.|A zebra crossing is striped and lies across the road.
1|Two mothers and two daughters share three apples, one each. How?|They are a grandmother, mother and daughter;One apple was cut;One had none;They had four apples|Count the people, not the names.|The middle woman is both a mother and a daughter.
1|What do you need to open before you can read the inside?|A book;A window;A door;A tin|It has a cover.|You open a book to read it.
1|What is easy to get into but hard to get out of?|Trouble;A car;Bed;A pool|Your mum might warn you about it.|Trouble is easy to start and hard to leave.
1|A box holds 3 cats. Each cat sees 2 cats. How many cats are in the box?|3;5;6;9|Each cat sees the other two.|Three cats, and each sees the other two.
1|A baker sells 12 loaves and has 3 left. How many loaves did he bake?|15;12;9;3|Add what was sold and what is left.|12 sold plus 3 left makes 15.
1|Which can you see more of in the dark than in daylight?|Stars;Clouds;Birds;Colours|Look up at night.|At night the stars appear. By day the sun hides them.
1|What goes all around a garden but never moves?|A fence;A gardener;A cat;A hose|It keeps rabbits out.|A fence runs round the garden and stays put.
1|What is black when clean and white when dirty?|A chalkboard;A sock;Snow;A cat|Teachers used to write on it.|Chalk marks make a blackboard look white.
1|What can you break without touching it?|A promise;A plate;A twig;A bone|You make one with words.|A promise breaks when you do not keep it.
1|What stays where it is when it goes off?|An alarm clock;A rocket;A firework;A light bulb|It rings in the morning.|An alarm goes off but stays on the bedside table.
1|What tastes better than it smells?|Your tongue;Cheese;Coffee;Soap|What does the tasting?|Your tongue does all the tasting.
1|What is yours but you never see it with your own eyes, unless you use a mirror?|Your face;Your hands;Your feet;Your knees|Look at a photo of yourself.|You can never look at your own face directly.
1|A clock shows 3 o'clock. What angle do the hands make?|A right angle;A straight line;No angle;A full turn|Picture the hands at 12 and 3.|From 12 to 3 is a quarter turn, a right angle.
1|What has a single wheel and two handles and is pushed in gardens?|A wheelbarrow;A bicycle;A pram;A lawn mower|It carries soil.|A wheelbarrow rolls on one wheel.
1|What comes once in a minute, twice in a moment and never in a thousand years?|The letter M;The second hand;A sneeze;A blink|Look at the spelling.|Minute has one M, moment has two, thousand years has none.
1|I am tall when I am young and short when I am old. What am I?|A candle;A tree;A person;A pencil case|I glow while I shrink.|A candle burns down as it ages.
1|You have a full glass and an empty glass. How can you make both half full?|Pour half from the full glass into the empty one;Drink half;Fill both again;Turn one upside down|Share it out.|Pouring half across leaves each glass half full.
1|A dog walks into a field and runs halfway in. How far can it run into the field?|Halfway, then it is running out;All the way;A quarter;Nowhere|After the middle, which way is it going?|Past the middle it is running out of the field.
1|Where can you find roads without cars and rivers without water?|On a map;In a desert;In a dream;In a museum|Unfold it.|A map shows roads and rivers as lines.
1|What has eyes but cannot see, and grows underground?|A potato;A mole;A worm;A seed|Chips are made of it.|A potato has little buds called eyes.
1|What is made of water but dies when you put it in water?|An ice cube;A fish;A cloud;Steam|It melts back into what it came from.|Ice turns back into water when it sits in water.
"""

internal val RiddleBookMid = """
2|An electric train runs north and the wind blows south. Which way does its smoke go?|There is no smoke;North;South;Straight up|What powers the train?|Electric trains make no smoke at all.
2|How many times can you take 4 away from 20?|Once, then it is 16;Five times;Four times;As often as you like|After the first time, is it still 20?|The first time you take 4 from 20. After that you take it from 16.
2|A doctor's brother has no brothers. How is that possible?|The doctor is his sister;He is adopted;He is an only child;They are twins|Do not picture a man.|The doctor is a woman, so he has a sister, not a brother.
2|What can be heard and caught but never seen?|A cold;A sound;A ghost;A fish|You catch it in winter.|You can hear a sneeze and catch a cold, but you cannot see a cold.
2|A man pushes his car to a hotel and tells the owner he is bankrupt. Why?|He is playing a board game;He ran out of fuel;He lost his wallet;He sold the car|The car is very small.|In a property board game, landing on a hotel you cannot pay for ends your game.
2|What occurs once in every year, twice in every week and never in a day?|The letter E;A Monday;A full moon;Payday|Spell the words.|Year has one E, week has two, day has none.
2|If two is company and three is a crowd, what are four and five?|Nine;A party;A team;Too many|Do the sum.|Four and five make nine.
2|What can you make that nobody else can see, even if they look?|Noise;A wish;A mess;A cake|It is heard, not seen.|A noise can be heard, but nobody can see it.
2|A woman shoots a photo of her husband, holds him under water for five minutes and hangs him up. Later they go out for dinner. How?|She developed his photo;She is a diver;It is a film;He is a fish|Think of old cameras.|She shot a picture, developed it in water and hung it to dry.
2|What can you hold in your right hand but never in your left hand?|Your left elbow;A pen;A coin;Your right hand|Try touching your own arm.|Your right hand can hold your left elbow. Your left hand cannot.
2|Which is correct: 'the yolk of the egg is white' or 'the yolk of the egg are white'?|Neither, yolks are yellow;Is white;Are white;Both|What colour is a yolk?|A yolk is yellow, so both sentences are wrong.
2|A plane crashes exactly on the border of two countries. Where do they bury the survivors?|Nowhere, survivors are alive;In the first country;In the second country;On the border|Who are survivors?|Survivors are alive and are not buried.
2|If an electric clock loses power for an hour, how many hours late is it when the power returns?|One hour;No time;Two hours;Twelve hours|It stopped while the time went on.|It stood still for an hour, so it is one hour behind.
2|You enter a dark cabin with one match, a candle, a lamp and a stove. What do you light first?|The match;The candle;The lamp;The stove|Before any of them...|You have to light the match first.
2|What is it that you can keep while giving it to someone else every day?|A smile;A coin;A hat;A biscuit|Share it with your face.|A smile can be given away and you still have it.
2|What do you get when you cross a river and a bridge?|To the other side;Wet;A boat;A troll|Read 'cross' plainly.|Crossing a river by bridge takes you to the other side.
2|A boy and his mother are both called Sam. How is that possible?|Sam is a name for both;She is a twin;It is a nickname;He is adopted|Names can be shared.|Sam works for Samantha and for Samuel.
2|Before Mount Everest was found, what was the highest mountain in the world?|Mount Everest;K2;Kilimanjaro;Mont Blanc|Was it shorter before anyone measured it?|It was the highest all along, whether found or not.
2|Which word in English becomes shorter when you add two letters to it?|Short;Long;Tiny;Small|Try adding the letters e and r.|Short plus 'er' makes 'shorter'.
2|What has 13 hearts but no other organs?|A pack of cards;A deck chair;A robot;A love letter|Play a game of snap.|A pack has 13 cards in the hearts suit.
2|A girl was born in 2008 but has had only 3 birthdays by 2022 in 2022. How?|She was born on 29 February;She is a cat;She forgets;She lives on a ship|Some dates come once every four years.|Born on 29 February, she only has a real birthday in leap years.
2|What has a head, a foot and four legs but you sleep on it, not with it?|A bed;A table;A horse;A dog|Tuck yourself in.|A bed has a head end, a foot end and four legs.
2|Take two apples from three apples. How many apples do you have?|Two;One;Three;None|How many did you take?|You took two, so you have two.
2|A pilot falls asleep on a long flight but nobody is in danger. Why?|The plane is on the ground;There are two pilots;It is a glider;He is in a dream|Where is the plane?|The plane was parked, so the nap hurt nobody.
2|What is always coming but never arrives?|Tomorrow;The post;Winter;A train|When it comes, it has a new name.|When tomorrow comes, it is called today.
2|What has many needles but never sews?|A pine tree;A tailor;A hedgehog;A clock|It is green all winter.|A pine tree's leaves are needles.
2|What has branches but no fruit, trunk or leaves?|A bank;A tree;A river;A family|It holds money.|A bank has branches in many towns.
2|I am always hungry and must be fed, but if you give me water I die. What am I?|Fire;A plant;A puppy;A fish|Keep me burning.|Fire eats fuel but water puts it out.
2|What word has three double letters in a row?|Bookkeeper;Balloon;Committee;Mississippi|Someone who looks after accounts.|B-OO-KK-EE-PER has oo, kk and ee one after another.
2|What can go up a chimney when down, but not down a chimney when up?|An umbrella;Smoke;Santa;A cat|You open it in the rain.|A closed umbrella fits up a chimney. An open one will not fit down.
2|What travels faster: heat or cold?|Heat, because you can catch a cold;Cold;They are equal;Neither|A joke about sneezing.|You can catch a cold, so cold must be slower.
2|What has a heart that does not beat?|An artichoke;A robot;A statue;A rock|A vegetable with leaves like scales.|An artichoke has a soft heart in the middle.
2|There are six eggs in a basket. Six people take one egg each, yet one egg stays in the basket. How?|The last person took the basket too;One egg was fake;They shared;There were seven|Where did the last egg go?|The sixth person took the basket with the egg still in it.
2|What has three feet but cannot walk?|A yardstick;A sock;A snake;A bird|It is a ruler.|A yardstick is three feet long.
2|What is cut on a table but never eaten?|A pack of cards;A cake;Bread;Cheese|Before you deal.|You cut the deck before dealing.
2|A man lives on the 10th floor but takes the lift to the 7th and walks up, unless it rains. Why?|He is too short to reach the 10th button, but uses his umbrella when wet;He likes stairs;The lift is broken;He visits a friend|How does rain help him?|He can only reach the 7th button, unless he has an umbrella to press 10.
2|What has keys, but no locks, and space, but no room, and you can enter but cannot go inside?|A keyboard;A piano;A car;A spaceship|You are probably near one.|A keyboard has keys, a space bar and an Enter key.
2|What has an eye in the middle of a storm?|A hurricane;A cyclops;A camera;A peacock|The calm spot in a big storm.|The calm centre of a hurricane is called its eye.
2|Two fathers and two sons go fishing. They catch three fish, and each has one. How?|They are a grandfather, father and son;One fish was shared;They caught four;One did not fish|Count the people again.|Three people: a grandad, his son and his grandson.
2|A man is looking at a photo. He says: brothers and sisters I have none, but that man's father is my father's son. Who is in the photo?|His son;Himself;His father;His brother|My father's son, with no brothers, is me.|'My father's son' is the speaker, so the man in the photo is his son.
2|What is greater than a king, worse than a monster, the poor have it, the rich need it and if you eat it you starve?|Nothing;Gold;Bread;Time|Read 'nothing' into each line.|Nothing is greater than a king, the poor have nothing, and eating nothing starves you.
2|Which word starts with E, ends with E and holds only one letter?|Envelope;Eagle;Engine;Exercise|It holds a letter you post.|An envelope holds one letter.
2|What is next in this line: 1, 1, 2, 3, 5, 8, ?|13;11;10;16|Add the two numbers before.|Each number is the sum of the two before it: 5 + 8 = 13.
2|What is next in this line: 2, 4, 8, 16, ?|32;20;24;18|Each step doubles.|16 doubled is 32.
2|What is next in this line: 1, 4, 9, 16, ?|25;20;23;36|1x1, 2x2, 3x3...|These are square numbers. 5 x 5 = 25.
2|What letter comes next: J, F, M, A, M, J, J, ?|A;S;O;B|Think of the year.|They are the first letters of the months. August comes next.
2|What letter comes next: M, T, W, T, F, S, ?|S;M;T;F|Days of the week.|Monday to Saturday, then Sunday.
2|What comes next: O, T, T, F, F, S, S, E, ?|N;T;E;O|One, two, three...|They are first letters of the numbers. Nine starts with N.
2|Half of two plus two equals what?|3;2;4;1|Do the half first.|Half of two is one, plus two is three.
2|If three cats catch three mice in three minutes, how long do 100 cats take to catch 100 mice?|3 minutes;100 minutes;33 minutes;1 minute|Each cat catches one mouse.|Each cat needs three minutes for one mouse, whatever the number of cats.
2|A bat and a ball cost 1 pound 10 in total. The bat costs 1 pound more than the ball. How much is the ball?|5 pence;10 pence;1 pound;15 pence|Check: the bat would then cost what?|Ball 5p, bat 1 pound 05p: together 1 pound 10.
2|How many times does the digit 1 appear on a clock face with numbers 1 to 12?|5;4;3;6|Look at 10, 11 and 12 as well.|1, 10, 11 (twice) and 12 give five 1s.
2|If you are in a race and you overtake the last runner, what place are you in?|That cannot happen;Last;Second to last;First|Who can be behind the last runner?|Nobody can be behind the last runner to overtake them.
2|What can you add to a bucket of water to make it lighter?|A hole;Ice;Air;Salt|Let something out.|A hole lets the water drain, so the bucket gets lighter.
2|A man walked in the rain for an hour without an umbrella or hat, and not one hair got wet. How?|He was bald;He ran fast;He wore a hood;It was a light rain|Look at his head.|With no hair, no hair could get wet.
2|What can you put in a pocket that leaves it emptier than before?|A hole;A tissue;Your hand;A coin|What happens if you cut the cloth?|A hole lets everything fall out.
2|What has a lot of memories but owns nothing?|A photo album;A grandparent;A brain;A diary|It holds pictures.|An album is full of memories but owns nothing.
2|What is the beginning of eternity, the end of time and space, and the beginning of every end?|The letter E;Zero;Stars;Sunrise|Look at the letters.|Eternity starts with E, time and space end in E, and end starts with E.
2|Tom's father has five sons: Ten, Twenty, Thirty, Forty, and who?|Tom;Fifty;Sixty;Zero|Read the first word.|The father is Tom's father, so Tom is a son.
2|A truck is stuck under a low bridge. How do you free it without digging or cutting?|Let some air out of the tyres;Push it;Lift the bridge;Wait for night|Make the truck a bit lower.|Softer tyres lower the truck so it can roll out.
2|How can you drop a raw egg onto a concrete floor without cracking the floor?|Concrete floors are hard to crack;Hold it low;Use a towel;Drop it slowly|Which might crack, the egg or the floor?|An egg cannot crack a concrete floor.
2|Which is worth more: a new 10 pound note or an old one?|They are worth the same;The new one;The old one;It depends|Both are ten pounds.|Both notes are worth ten pounds.
2|What can be swallowed but can also swallow you?|Pride;Water;A whale;A story|A feeling.|You swallow your pride, and pride can swallow you up.
2|How many birthdays does the average person have?|One;About 80;365;12|You are born once.|You are born once, then celebrate the date each year.
2|If a red house is made of red bricks and a blue house of blue bricks, what is a greenhouse made of?|Glass;Green bricks;Wood;Leaves|Plants grow in it.|A greenhouse is made of glass.
2|What has a face that never frowns and a back that never bends, and it lies with you every night?|A pillow;A clock;A book;A mirror|Fluff it up.|A pillow lies on your bed every night.
2|A man buys a horse for 60, sells it for 70, buys it back for 80 and sells it again for 90. How much has he gained?|20;10;0;30|Count each deal on its own.|He gained 10 on each sale: 20 in all.
2|What do the numbers 11, 69 and 88 have in common?|They look the same upside down;They are odd;They add to 168;They are all even|Turn the page round.|Turned upside down, 11, 69 and 88 read the same.
2|What is next: 3, 6, 9, 12, ?|15;14;18;16|Add the same each time.|Each number goes up by 3.
2|What is next: 100, 90, 81, 73, ?|66;63;64;65|The gaps are 10, 9, 8...|73 minus 7 is 66.
"""

internal val RiddleBookHard = """
3|Two boys are born at the same hour of the same day to the same mother, yet they are not twins. How?|They are two of triplets;One was adopted;Different years;They are cousins|There might have been a third.|Two of three babies born together are triplets, not twins.
3|A man drives with no lights on, the moon is not out, and a cat dressed in black crosses the road. How does he see it?|It is daytime;The cat's eyes glow;He hears it;He has night vision|Who said it was night?|It was broad daylight.
3|A woman has 7 children. Half of them are boys. How can that be?|They are all boys, so half are boys too;One is a twin;She has 14;It cannot|What if all of them are boys?|If all seven are boys, then half of them are certainly boys.
3|What number becomes zero when you cut it in half?|8;6;0;10|Draw it and cut it across.|Cut an 8 across the middle and you get two zeros.
3|How do you make the number seven even without adding, taking away or multiplying?|Take away the S;Double it;Turn it over;Add one|Look at the word 'seven'.|Remove the S from 'seven' and it says 'even'.
3|Which three numbers give the same answer whether you add them or multiply them?|1, 2 and 3;2, 2 and 2;0, 0 and 0 only;1, 1 and 1|Try the first three counting numbers.|1 + 2 + 3 = 6 and 1 x 2 x 3 = 6.
3|A clock strikes 6 in 5 seconds. How long does it take to strike 12?|11 seconds;10 seconds;12 seconds;6 seconds|Count the gaps between the strikes.|Six strikes have 5 gaps, one second each. Twelve strikes have 11 gaps.
3|A snail climbs 3 metres up a 10 metre wall each day and slides 2 metres back each night. On which day does it reach the top?|Day 8;Day 10;Day 7;Day 9|On the last day it does not slide back.|After 7 days it is 7 m up. On day 8 it climbs 3 m and reaches 10 m.
3|You have a 3 litre jug and a 5 litre jug. What is the least number of pourings to measure exactly 4 litres?|6;4;5;8|Fill the 5, pour into the 3, empty the 3...|Fill 5, pour into 3, empty 3, pour 2 across, fill 5, top up the 3: six steps.
3|If 5 machines make 5 widgets in 5 minutes, how long do 100 machines take to make 100 widgets?|5 minutes;100 minutes;20 minutes;1 minute|One machine makes one widget in...|Each machine makes one widget in 5 minutes, however many there are.
3|A lily patch doubles every day and covers the pond on day 48. On which day did it cover half?|Day 47;Day 24;Day 46;Day 12|Go back one day.|It doubles daily, so the day before full it was half.
3|Which is more: six dozen dozen or half a dozen dozen?|Six dozen dozen;Half a dozen dozen;They are equal;Neither|Read the words carefully.|Six dozen dozen is 864. Half a dozen dozen is 72.
3|A father is 4 times as old as his son. In 20 years he will be twice as old. How old is the son now?|10;5;20;15|Try 10 and 40.|Son 10, father 40. In 20 years, 30 and 60.
3|What is next: 1, 11, 21, 1211, 111221, ?|312211;122111;111222;211211|Read each line out loud.|Each line describes the one before: three 1s, two 2s, one 1.
3|What is next: 2, 3, 5, 7, 11, ?|13;12;15;14|Only divisible by 1 and itself.|These are prime numbers. 13 comes next.
3|What is next: 1, 2, 6, 24, ?|120;48;96;72|Multiply by 2, then 3, then 4...|24 times 5 is 120.
3|What is next: 1, 3, 6, 10, 15, ?|21;20;18;25|Add 2, then 3, then 4...|15 plus 6 is 21.
3|If yesterday was the day before Friday, what day is tomorrow?|Saturday;Friday;Sunday;Thursday|Find today first.|Yesterday was Thursday, so today is Friday and tomorrow is Saturday.
3|If today is Wednesday, what day is 100 days from now?|Friday;Wednesday;Thursday;Monday|100 days is 14 weeks and 2 days.|14 weeks bring you back to Wednesday. 2 more days make Friday.
3|In a family, each daughter has the same number of brothers as sisters, and each son has twice as many sisters as brothers. How many children?|7;5;6;8|Try 4 girls and 3 boys.|4 girls and 3 boys: a girl has 3 sisters and 3 brothers. A boy has 4 sisters and 2 brothers.
3|A man has 53 socks in a drawer: 21 blue, 15 black and 17 red. In the dark, how many must he take to be sure of a matching pair?|4;3;22;40|There are three colours.|With three colours, four socks must include two of one colour.
3|How many times can you fold a sheet of normal paper in half by hand?|About seven;Fifty;Twenty;Hundreds|Each fold doubles the thickness.|Each fold doubles it. After about seven it is too thick to fold.
3|Three light switches outside a room work one bulb inside. You may enter once. How do you find the right switch?|Turn one on for a while, then switch it off and another on, then feel the bulb;Guess;Flip each quickly;Ask someone|Bulbs get warm.|On means lit, off but warm means the first, off and cold means the third.
3|A rope ladder hangs over a ship's side with rungs 30 cm apart. The tide rises 1 metre. How many rungs are under water now?|The same as before;Three more;Four more;Ten more|The ship floats.|The ship rises with the tide, and so does the ladder.
3|What can you hold, but never with your hands, and it disappears if you count it out loud?|Your breath;Water;Sand;Time|Try holding it while counting.|Count out loud and your held breath is gone.
3|Which weighs more on the Moon: a kilo of iron or a kilo of feathers?|They weigh the same;The iron;The feathers;Neither weighs anything|The Moon pulls both alike.|Both are one kilo of mass, so the Moon pulls them equally.
3|You see a boat full of people, yet there is not a single person on board. How?|They are all married couples;It is a ghost ship;They are robots;It is a toy|'Single' has another meaning.|Everyone on board is married, so nobody is single.
3|A bus driver goes the wrong way down a one-way street and is not stopped. Why?|He is walking;It is night;He is the police;The street is empty|Is he driving at all?|The bus driver is on foot that day.
3|What starts with P, ends with E and has thousands of letters?|Post office;Purple;Puzzle;Page|Letters can be posted.|A post office holds thousands of letters.
3|If an egg is thrown and travels 3 metres without breaking, how is it possible?|It did not break in the first 3 metres;It was boiled;It was plastic;It landed on grass|When does an egg break?|It only breaks when it lands, after the 3 metres.
3|How much earth is in a hole 1 metre wide, 1 metre long and 1 metre deep?|None;One cubic metre;Half a cubic metre;A tonne|What makes a hole a hole?|A hole is empty, so it holds no earth.
3|A cowboy rides into town on Friday, stays three days and leaves on Friday. How?|His horse is called Friday;He rode fast;It is a different week;He never left|Who is Friday?|He arrived and left riding a horse named Friday.
3|What is the next letter: A, E, F, H, I, K, L, M, N, ?|T;O;P;Q|Look at the shapes: only straight lines.|These capitals are made of straight lines only. T is next.
3|What is the next number: 8, 5, 4, 9, 1, 7, 6, ?|3;2;0;9|Spell them out. Only the digits 0 to 9 are used.|Spelled out they are in alphabetical order: eight, five, four, nine, one, seven, six, three.
3|How many squares are on a chess board, counting every size?|204;64;100;256|Squares of 1x1, 2x2, up to 8x8.|64 + 49 + 36 + 25 + 16 + 9 + 4 + 1 = 204.
3|You are given 9 coins and one is lighter. With a balance, how few weighings find it for sure?|2;3;4;1|Split them into three groups.|Weigh 3 against 3, then 1 against 1 from the lighter group.
3|What do you call a word made from the letters of another word, like 'listen' and 'silent'?|An anagram;A palindrome;A rhyme;A synonym|Shuffle the letters.|Words from the same letters are anagrams.
3|Which word reads the same backwards: level, letter, ladder or lever?|Level;Letter;Ladder;Lever|Read each from right to left.|LEVEL backwards is LEVEL.
3|A man fell from a 30 metre ladder onto concrete but was unhurt. How?|He fell off the bottom step;He bounced;He wore a helmet;It was a dream|How high was he?|He slipped off the lowest step.
3|How can 8 + 8 equal 4?|When you think of time, 8 hours after 8 o'clock is 4 o'clock;It cannot;In Roman numerals;Upside down|Look at a clock.|Eight hours after eight o'clock it is four o'clock.
3|How can 10 + 3 equal 1?|10 o'clock plus 3 hours is 1 o'clock;It cannot;In binary;Using fractions|Use a clock again.|Three hours after ten o'clock the clock shows one.
3|Name three days in a row without using Monday to Sunday.|Yesterday, today and tomorrow;Weekend days;Holidays;Leap days|Words about time.|Yesterday, today and tomorrow are three days in a row.
"""
