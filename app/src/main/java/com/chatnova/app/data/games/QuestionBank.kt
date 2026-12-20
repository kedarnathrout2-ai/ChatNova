package com.chatnova.app.data.games

import com.chatnova.app.util.FunZoneLogic

/** One multiple-choice question. [answer] is the index of the right option in [options]. */
data class Question(val prompt: String, val options: List<String>, val answer: Int)

/** The Fun Zone games. [scored] games give points once per day; the others are just for fun. */
enum class FunGame(val id: String, val title: String, val scored: Boolean) {
    QUIZ("quiz", "Daily Quiz", true),
    EMOJI("emoji", "Emoji Guess", true),
    MOVIE("movie", "Guess the Movie", true),
    WORD("word", "Word Guess", true),
    PUZZLE("puzzle", "Brain Puzzle", true),
    TRIVIA("trivia", "Daily Trivia", true),
    QOTD("qotd", "Question of the Day", true),
    THIS_OR_THAT("this_or_that", "This or That", false),
}

/**
 * Bundled question banks. Every question here was written for this app and has one clear answer.
 * Each day, every member gets the same [ROUND_SIZE] questions from the bank, chosen by the day number.
 */
object QuestionBank {
    const val ROUND_SIZE = 5

    /** Pairs for the "This or That" game. These have no right answer, so they score nothing. */
    val thisOrThatPairs: List<Pair<String, String>> = listOf(
        "Chai" to "Coffee",
        "Monsoon" to "Summer",
        "Mountains" to "Beach",
        "Cricket" to "Football",
        "Movies at home" to "Movies in a theatre",
        "Morning walk" to "Night walk",
        "Books" to "Podcasts",
        "Dosa" to "Pizza",
        "Train journey" to "Road trip",
        "Sunrise" to "Sunset",
    )

    fun bank(game: FunGame): List<Question> = when (game) {
        FunGame.QUIZ -> quiz
        FunGame.EMOJI -> emoji
        FunGame.MOVIE -> movie
        FunGame.WORD -> word
        FunGame.PUZZLE -> puzzle
        FunGame.TRIVIA -> trivia
        FunGame.QOTD -> questionOfDay
        FunGame.THIS_OR_THAT -> emptyList()
    }

    /** Today's questions for a game. The same for every member on the same day. */
    fun todaysRound(game: FunGame, dayNumber: Long, count: Int = ROUND_SIZE): List<Question> {
        val items = bank(game)
        if (items.isEmpty()) return emptyList()
        val start = FunZoneLogic.dailyIndex(dayNumber, items.size, salt = game.ordinal.toLong())
        val take = minOf(count, items.size)
        return (0 until take).map { items[(start + it) % items.size] }
    }

    private val quiz = listOf(
        Question("Capital of Australia?", listOf("Sydney", "Melbourne", "Canberra", "Perth"), 2),
        Question("Which planet is known as the Red Planet?", listOf("Venus", "Mars", "Jupiter", "Saturn"), 1),
        Question("How many players of one cricket team are on the field?", listOf("9", "11", "13", "15"), 1),
        Question("Which gas do plants take in for photosynthesis?", listOf("Oxygen", "Nitrogen", "Carbon dioxide", "Hydrogen"), 2),
        Question("Who wrote the Ramcharitmanas?", listOf("Tulsidas", "Kabir", "Surdas", "Premchand"), 0),
        Question("Largest ocean on Earth?", listOf("Atlantic", "Indian", "Arctic", "Pacific"), 3),
        Question("How many sides does a hexagon have?", listOf("4", "5", "6", "8"), 2),
        Question("Which metal is liquid at room temperature?", listOf("Iron", "Mercury", "Lead", "Tin"), 1),
        Question("What is the square root of 144?", listOf("10", "11", "12", "14"), 2),
        Question("Which festival is known as the festival of lights?", listOf("Holi", "Diwali", "Eid", "Onam"), 1),
        Question("Which organ pumps blood through the body?", listOf("Liver", "Lungs", "Heart", "Kidney"), 2),
        Question("How many days are in a leap year?", listOf("364", "365", "366", "367"), 2),
        Question("What is the smallest prime number?", listOf("0", "1", "2", "3"), 2),
        Question("Currency of Japan?", listOf("Yen", "Won", "Yuan", "Ringgit"), 0),
        Question("Which animal is called the Ship of the Desert?", listOf("Camel", "Horse", "Donkey", "Ostrich"), 0),
    )

    private val emoji = listOf(
        Question("Slice of pizza", listOf("Pasta", "Pizza", "Sushi", "Burger"), 1),
        Question("Cricket bat and trophy", listOf("Cricket", "Football", "Tennis", "Hockey"), 0),
        Question("Moon and stars", listOf("Night sky", "Morning", "Rainbow", "Sunrise"), 0),
        Question("Book and caterpillar", listOf("Bookworm", "Library", "Pencil", "Garden"), 0),
        Question("Snowflake and snowman", listOf("Winter", "Ice cream", "Snowman", "Blizzard"), 2),
        Question("Ice cube and a cold drink", listOf("Hot tea", "Milkshake", "Iced drink", "Soup"), 2),
        Question("Birthday cake and candle", listOf("Wedding", "Birthday", "Diwali", "Anniversary"), 1),
        Question("Rocket and moon", listOf("Sun trip", "Moon mission", "Ocean dive", "Train ride"), 1),
        Question("Ghost and pumpkin", listOf("Christmas", "Halloween", "Holi", "Eid"), 1),
        Question("Headphones and music note", listOf("Reading", "Gaming", "Music", "Cooking"), 2),
        Question("Light bulb and brain", listOf("Idea", "Dream", "Memory", "Sleep"), 0),
        Question("Beach umbrella and palm tree", listOf("Desert", "Beach holiday", "Forest", "Mountain"), 1),
        Question("Car and wind lines", listOf("Parked car", "Fast driving", "Car wash", "Traffic jam"), 1),
        Question("Rain cloud and umbrella", listOf("Sun", "Rain", "Snow", "Wind"), 1),
        Question("Lion and crown", listOf("Lion King", "Tiger King", "Jungle Book", "Zoo"), 0),
    )

    private val movie = listOf(
        Question("A boy who lives under the stairs finds out he is a wizard.", listOf("Narnia", "Percy Jackson", "Harry Potter", "Eragon"), 2),
        Question("A lion cub must take his place as king.", listOf("The Lion King", "Madagascar", "Tarzan", "The Jungle Book"), 0),
        Question("A toy cowboy feels threatened by a new space ranger.", listOf("Cars", "Up", "Toy Story", "Brave"), 2),
        Question("Three friends at an engineering college learn that success is not about marks.", listOf("Dangal", "Lagaan", "Taare Zameen Par", "3 Idiots"), 3),
        Question("A boy from a Mumbai slum wins a TV quiz show.", listOf("Gully Boy", "Dil Chahta Hai", "Slumdog Millionaire", "Chak De India"), 2),
        Question("A man with short-term memory loss hunts for his wife's killer.", listOf("Memento", "Inception", "Interstellar", "The Prestige"), 0),
        Question("A thief enters people's dreams to steal secrets.", listOf("Tenet", "Dunkirk", "Inception", "Gravity"), 2),
        Question("A panda becomes a kung fu warrior.", listOf("Mulan", "Shrek", "Madagascar", "Kung Fu Panda"), 3),
        Question("A rat dreams of becoming a chef in Paris.", listOf("Ice Age", "Coco", "Ratatouille", "Cars"), 2),
        Question("Friends set out on a road trip to Spain.", listOf("Dil Chahta Hai", "Zindagi Na Milegi Dobara", "Andaz Apna Apna", "Queen"), 1),
        Question("A small robot cleans up a dying Earth and falls in love.", listOf("Cars", "Up", "Brave", "WALL-E"), 3),
        Question("A clownfish searches the ocean for his lost son.", listOf("Moana", "Finding Nemo", "Shark Tale", "Aquaman"), 1),
        Question("A family of superheroes tries to live a normal suburban life.", listOf("Megamind", "Despicable Me", "The Incredibles", "Big Hero 6"), 2),
        Question("An ogre's swamp is invaded by fairy tale creatures.", listOf("Hoodwinked", "Puss in Boots", "Gnomeo and Juliet", "Shrek"), 3),
        Question("A boy and a girl fall in love on a Europe trip, but her father has promised her to someone else.", listOf("Kuch Kuch Hota Hai", "Veer-Zaara", "Hum Aapke Hain Koun", "DDLJ"), 3),
    )

    private val word = listOf(
        Question("Yellow fruit that monkeys love", listOf("Mango", "Banana", "Papaya", "Lemon"), 1),
        Question("Animal that says moo", listOf("Goat", "Cow", "Horse", "Sheep"), 1),
        Question("Colour of a clear daytime sky", listOf("Red", "Green", "Blue", "Pink"), 2),
        Question("The largest bird that cannot fly", listOf("Eagle", "Ostrich", "Parrot", "Crow"), 1),
        Question("Season that comes after winter in the northern hemisphere", listOf("Autumn", "Summer", "Spring", "Monsoon"), 2),
        Question("Tool used to write with graphite", listOf("Pen", "Pencil", "Eraser", "Brush"), 1),
        Question("Room in a house where food is cooked", listOf("Bedroom", "Kitchen", "Garage", "Balcony"), 1),
        Question("Red sauce made from tomatoes", listOf("Mayonnaise", "Ketchup", "Mustard", "Honey"), 1),
        Question("How many continents are there?", listOf("Five", "Six", "Seven", "Eight"), 2),
        Question("Person who paints pictures on canvas", listOf("Doctor", "Artist", "Pilot", "Farmer"), 1),
        Question("Large body of salt water", listOf("Desert", "Ocean", "Mountain", "Forest"), 1),
        Question("The study of living things", listOf("Geology", "Biology", "Astronomy", "Chemistry"), 1),
    )

    private val puzzle = listOf(
        Question("What comes next: 2, 4, 8, 16, ?", listOf("24", "30", "32", "36"), 2),
        Question("A bat and a ball cost 110 rupees in total. The bat costs 100 rupees more than the ball. What does the ball cost?", listOf("10", "5", "15", "1"), 1),
        Question("Which number does not belong: 3, 5, 9, 11?", listOf("3", "5", "9", "11"), 2),
        Question("If 3 cats catch 3 mice in 3 minutes, how many minutes do 100 cats need to catch 100 mice?", listOf("3", "100", "33", "1"), 0),
        Question("What comes next: 1, 1, 2, 3, 5, 8, ?", listOf("11", "12", "13", "15"), 2),
        Question("What is the angle between the hands of a clock at 3:00?", listOf("60 degrees", "90 degrees", "120 degrees", "180 degrees"), 1),
        Question("How many squares are on a chessboard?", listOf("56", "64", "72", "81"), 1),
        Question("Rahul is taller than Amit. Amit is taller than Sam. Who is the shortest?", listOf("Rahul", "Amit", "Sam", "Cannot tell"), 2),
        Question("What is 15 percent of 200?", listOf("25", "30", "35", "20"), 1),
        Question("What is the sum of the angles in a triangle?", listOf("90 degrees", "180 degrees", "270 degrees", "360 degrees"), 1),
        Question("A man has 3 sons and each son has one sister. How many children does he have?", listOf("3", "4", "5", "6"), 1),
        Question("How many months in a year have 28 days?", listOf("1", "7", "12", "2"), 2),
        Question("What comes next: A, C, F, J, ?", listOf("K", "M", "N", "O"), 3),
        Question("Which is heavier: 1 kg of cotton or 1 kg of iron?", listOf("Cotton", "Iron", "Same", "Depends on the room"), 2),
        Question("Which is the next prime number after 7?", listOf("8", "9", "10", "11"), 3),
    )

    private val trivia = listOf(
        Question("Largest hot desert in the world?", listOf("Thar", "Sahara", "Gobi", "Kalahari"), 1),
        Question("Who was the first Prime Minister of India?", listOf("Jawaharlal Nehru", "Sardar Patel", "Mahatma Gandhi", "B. R. Ambedkar"), 0),
        Question("National animal of India?", listOf("Lion", "Bengal tiger", "Elephant", "Peacock"), 1),
        Question("Which planet has the most known moons?", listOf("Jupiter", "Saturn", "Uranus", "Neptune"), 1),
        Question("How many bones are in an adult human body?", listOf("196", "206", "216", "226"), 1),
        Question("Hardest natural mineral?", listOf("Gold", "Iron", "Diamond", "Quartz"), 2),
        Question("Who discovered penicillin?", listOf("Louis Pasteur", "Alexander Fleming", "Isaac Newton", "Marie Curie"), 1),
        Question("In which year did India become independent?", listOf("1942", "1947", "1950", "1939"), 1),
        Question("Chemical symbol for gold?", listOf("Ag", "Au", "Gd", "Go"), 1),
        Question("Longest bone in the human body?", listOf("Humerus", "Tibia", "Femur", "Radius"), 2),
        Question("Smallest country in the world by area?", listOf("Monaco", "Vatican City", "Nauru", "San Marino"), 1),
        Question("Who wrote the national anthem of India?", listOf("Bankim Chandra Chatterjee", "Rabindranath Tagore", "Allama Iqbal", "Mahatma Gandhi"), 1),
        Question("Element with the symbol O?", listOf("Osmium", "Oxygen", "Gold", "Oganesson"), 1),
        Question("How many players of a football (soccer) team are on the field for one side?", listOf("9", "10", "11", "12"), 2),
        Question("Largest organ of the human body?", listOf("Liver", "Brain", "Skin", "Heart"), 2),
        Question("Which gas makes up most of Earth's atmosphere?", listOf("Oxygen", "Nitrogen", "Argon", "Carbon dioxide"), 1),
        Question("Who is called the Father of the Nation in India?", listOf("Nehru", "Mahatma Gandhi", "Tilak", "Patel"), 1),
        Question("Fastest land animal?", listOf("Lion", "Horse", "Cheetah", "Greyhound"), 2),
        Question("Which sea lies on the west coast of India?", listOf("Bay of Bengal", "Arabian Sea", "Red Sea", "Dead Sea"), 1),
        Question("Mount Everest is part of which mountain range?", listOf("Andes", "Alps", "Himalayas", "Rockies"), 2),
    )

    private val questionOfDay = listOf(
        Question("Which language has the most native speakers?", listOf("English", "Hindi", "Mandarin Chinese", "Spanish"), 2),
        Question("How many hours of sleep do most adults need?", listOf("4 to 5", "7 to 9", "10 to 12", "12 to 14"), 1),
        Question("Freezing point of water in Celsius?", listOf("0", "10", "32", "100"), 0),
        Question("Which festival is known as the festival of colours?", listOf("Diwali", "Holi", "Pongal", "Onam"), 1),
        Question("Boiling point of water at sea level in Celsius?", listOf("90", "100", "110", "120"), 1),
        Question("Which instrument has 88 keys?", listOf("Guitar", "Violin", "Piano", "Flute"), 2),
        Question("Largest mammal on Earth?", listOf("Elephant", "Blue whale", "Giraffe", "Hippo"), 1),
        Question("How many colours are traditionally counted in a rainbow?", listOf("5", "6", "7", "8"), 2),
        Question("Which vitamin does the skin make when it gets sunlight?", listOf("Vitamin A", "Vitamin C", "Vitamin D", "Vitamin K"), 2),
        Question("Currency of the United Kingdom?", listOf("Euro", "Dollar", "Pound sterling", "Yen"), 2),
        Question("Planet closest to the Sun?", listOf("Venus", "Mercury", "Earth", "Mars"), 1),
        Question("Tallest animal on Earth?", listOf("Elephant", "Giraffe", "Ostrich", "Horse"), 1),
        Question("How many continents are there?", listOf("5", "7", "8", "6"), 1),
        Question("Most spoken language in Brazil?", listOf("Spanish", "Portuguese", "French", "English"), 1),
        Question("Which device measures earthquakes?", listOf("Barometer", "Seismograph", "Thermometer", "Anemometer"), 1),
    )
}
