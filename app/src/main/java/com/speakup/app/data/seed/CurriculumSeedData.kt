package com.speakup.app.data.seed

import com.speakup.app.domain.model.CefrLevel
import com.speakup.app.domain.model.DrillItem
import com.speakup.app.domain.model.FinalTask
import com.speakup.app.domain.model.GoalTrack
import com.speakup.app.domain.model.LessonUnit
import com.speakup.app.domain.model.PatternItem
import com.speakup.app.domain.model.RolePlayConfig
import com.speakup.app.domain.model.TaskType
import com.speakup.app.domain.model.UnitStatus
import com.speakup.app.domain.model.VocabularyItem

object CurriculumSeedData {

    val placementQuestions: List<String> = listOf(
        "Tell me about your morning routine. What do you usually do before noon?",
        "What is a memorable trip or experience you have had recently?",
        "If a friend felt stressed about work, what advice would you give them?",
        "Imagine your coffee order arrived cold at a cafe. How would you handle it politely?",
        "Do you think remote work improves people's lives overall? Why or why not?"
    )

    val freeTalkTopics: List<Pair<String, String>> = listOf(
        "Coffee Shop Catch-up" to "Chat casually about your weekend plans over coffee.",
        "Job Interview Warm-up" to "Practice answering 'Tell me about a challenge you solved.'",
        "Travel Delay at the Airport" to "Ask for rebooking options calmly and clearly.",
        "Weekend Movie Debate" to "Share your opinion on books vs. movie adaptations.",
        "Tech & Daily Habits" to "Discuss how smartphones change the way we focus."
    )

    val seedUnits: List<LessonUnit> = listOf(
        // A1 sample unit (completed for level map demo)
        LessonUnit(
            id = "A1-1",
            level = CefrLevel.A1,
            orderIndex = 1,
            title = "Introducing Yourself",
            goalTrack = GoalTrack.DAILY,
            patterns = listOf(
                PatternItem(
                    id = "a1-p1",
                    pattern = "I'm fromâ€¦ and I work asâ€¦",
                    meaning = "Share your hometown and job clearly",
                    examples = listOf(
                        "I'm from Seoul and I work as a designer.",
                        "I'm from Madrid and I work as a teacher.",
                        "I'm from Cairo and I study engineering."
                    )
                )
            ),
            vocabulary = listOf(
                VocabularyItem("hometown", "The city or town you grew up in", "My hometown is near the sea.")
            ),
            situation = "Meeting a new colleague on your first day.",
            warmUpQuestion = "Where are you from, and what do you enjoy doing in your free time?",
            drills = listOf(
                DrillItem(
                    id = "a1-d1",
                    taskType = TaskType.REPEAT_AFTER_ME,
                    targetPattern = "I'm fromâ€¦ and I work asâ€¦",
                    prompt = "Repeat: I'm from Tokyo and I work as a software developer.",
                    sampleAnswer = "I'm from Tokyo and I work as a software developer."
                )
            ),
            rolePlay = RolePlayConfig(
                character = "Maya",
                characterPersonality = "Warm, curious teammate",
                situation = "Grabbing coffee in the office kitchen on your first day.",
                learnerGoal = "Introduce yourself and ask Maya two questions.",
                openingLine = "Hi there! I don't think we've met yet. I'm Mayaâ€”what's your name?"
            ),
            finalTask = FinalTask(
                description = "Give a 30-second friendly self-introduction.",
                successCriteria = listOf("State your name and city", "Mention your job or study", "Ask one follow-up question")
            ),
            status = UnitStatus.UNLOCKED,
            estimatedMinutes = 15
        ),
        // A2 sample unit (completed for level map demo)
        LessonUnit(
            id = "A2-1",
            level = CefrLevel.A2,
            orderIndex = 1,
            title = "Ordering & Small Talk",
            goalTrack = GoalTrack.TRAVEL,
            patterns = listOf(
                PatternItem(
                    id = "a2-p1",
                    pattern = "Could I haveâ€¦ please?",
                    meaning = "Polite way to ask for food, drinks, or items",
                    examples = listOf(
                        "Could I have a flat white, please?",
                        "Could I have the menu, please?",
                        "Could I have some extra napkins, please?"
                    )
                )
            ),
            vocabulary = listOf(
                VocabularyItem("recommend", "Suggest something good", "What dish do you recommend?")
            ),
            situation = "Ordering breakfast at a busy neighborhood cafe.",
            warmUpQuestion = "What do you usually order when you visit a cafe?",
            drills = listOf(
                DrillItem(
                    id = "a2-d1",
                    taskType = TaskType.QUICK_QA,
                    targetPattern = "Could I haveâ€¦ please?",
                    prompt = "Order an iced tea politely.",
                    sampleAnswer = "Could I have an iced tea, please?"
                )
            ),
            rolePlay = RolePlayConfig(
                character = "Leo",
                characterPersonality = "Friendly barista",
                situation = "Busy morning rush at a London cafe.",
                learnerGoal = "Order a drink and a pastry politely.",
                openingLine = "Morning! What can I get started for you today?"
            ),
            finalTask = FinalTask(
                description = "Order a full meal and ask about ingredients.",
                successCriteria = listOf("Use 'Could I have...'", "Ask one question about the menu")
            ),
            status = UnitStatus.UNLOCKED,
            estimatedMinutes = 15
        ),
        // B1-1 (Full seed unit)
        LessonUnit(
            id = "B1-1",
            level = CefrLevel.B1,
            orderIndex = 1,
            title = "Talking About Experiences",
            goalTrack = GoalTrack.DAILY,
            patterns = listOf(
                PatternItem(
                    id = "b1-1-p1",
                    pattern = "I've neverâ€¦",
                    meaning = "Talk about something you have not done at any time in your life",
                    examples = listOf(
                        "I've never tried sushi, but I'd love to.",
                        "I've never been to South America before.",
                        "I've never spoken in front of a huge crowd."
                    )
                ),
                PatternItem(
                    id = "b1-1-p2",
                    pattern = "Have you everâ€¦?",
                    meaning = "Ask someone about their life experiences up to now",
                    examples = listOf(
                        "Have you ever traveled alone to another country?",
                        "Have you ever cooked a meal for ten people?",
                        "Have you ever missed a flight?"
                    )
                ),
                PatternItem(
                    id = "b1-1-p3",
                    pattern = "The best experience I've had wasâ€¦",
                    meaning = "Highlight a memorable life experience",
                    examples = listOf(
                        "The best experience I've had was hiking in Kyoto.",
                        "The best experience I've had was learning to surf last summer.",
                        "The best experience I've had was volunteering at a local festival."
                    )
                )
            ),
            vocabulary = listOf(
                VocabularyItem("memorable", "Easy to remember because it was special", "Our train ride through the Alps was truly memorable."),
                VocabularyItem("bucket list", "Things you want to do in your lifetime", "Seeing the northern lights is on my bucket list."),
                VocabularyItem("nervous", "Slightly worried or excited about something", "I felt nervous before my first speech."),
                VocabularyItem("worth it", "Good enough to justify the effort or cost", "The hike was tiring, but the view was worth it.")
            ),
            situation = "Chatting with a new friend over dinner about travel, food, and memorable first-time experiences.",
            warmUpQuestion = "What is something new or surprising you tried recently? How did it go?",
            drills = listOf(
                DrillItem(
                    id = "b1-1-d1",
                    taskType = TaskType.REPEAT_AFTER_ME,
                    targetPattern = "I've neverâ€¦",
                    prompt = "Say smoothly: I've never been scuba diving, but it's on my bucket list.",
                    sampleAnswer = "I've never been scuba diving, but it's on my bucket list."
                ),
                DrillItem(
                    id = "b1-1-d2",
                    taskType = TaskType.SENTENCE_TRANSFORM,
                    targetPattern = "Have you everâ€¦?",
                    prompt = "Turn this into a question about life experience: 'You went camping in the rain.'",
                    hint = "Start with 'Have you ever...'",
                    sampleAnswer = "Have you ever gone camping in the rain?"
                ),
                DrillItem(
                    id = "b1-1-d3",
                    taskType = TaskType.QUICK_QA,
                    targetPattern = "I've neverâ€¦",
                    prompt = "Have you ever eaten something really unusual? Answer using 'I've neverâ€¦' or 'I've triedâ€¦'.",
                    sampleAnswer = "I've never eaten insects, though I've tried spicy street food."
                ),
                DrillItem(
                    id = "b1-1-d4",
                    taskType = TaskType.FIX_THE_MISTAKE,
                    targetPattern = "Have you everâ€¦?",
                    prompt = "Fix this sentence aloud:",
                    wrongSentence = "Did you ever been to Canada before?",
                    hint = "Use 'Have you ever...' with the past participle.",
                    sampleAnswer = "Have you ever been to Canada before?"
                ),
                DrillItem(
                    id = "b1-1-d5",
                    taskType = TaskType.STORYTELLING,
                    targetPattern = "The best experience I've had wasâ€¦",
                    prompt = "Share a 2â€“3 sentence mini-story about a memorable trip or event.",
                    sampleAnswer = "The best experience I've had was visiting Lisbon. I got lost in the old streets and found an amazing bakery."
                ),
                DrillItem(
                    id = "b1-1-d6",
                    taskType = TaskType.PICTURE_DESCRIBE,
                    targetPattern = "I've neverâ€¦",
                    prompt = "Imagine a photo of hikers watching a sunrise above the clouds. Describe it and say if you've done it.",
                    picturePromptCaption = "Mountain hikers watching golden sunrise above sea of clouds",
                    sampleAnswer = "Two hikers are standing on a mountain peak above the clouds. I've never seen a sunrise that high up!"
                )
            ),
            rolePlay = RolePlayConfig(
                character = "Sam",
                characterPersonality = "Adventurous, friendly coworker who loves food and travel",
                situation = "Having dinner after work at a cozy restaurant and swapping life stories.",
                learnerGoal = "Ask Sam at least two 'Have you everâ€¦?' questions and share one experience you've never had.",
                maxTurns = 8,
                openingLine = "This place has amazing tacos! Have you ever tried anything really spicy on a trip?"
            ),
            finalTask = FinalTask(
                description = "Swap two life experiences with Sam and ask follow-up questions naturally.",
                successCriteria = listOf(
                    "Use 'I've never...' correctly once",
                    "Ask at least one 'Have you ever...?' question",
                    "Keep sentences connected without long pauses"
                )
            ),
            status = UnitStatus.UNLOCKED,
            estimatedMinutes = 18
        ),
        // B1-2 (Full seed unit)
        LessonUnit(
            id = "B1-2",
            level = CefrLevel.B1,
            orderIndex = 2,
            title = "Giving Advice",
            goalTrack = GoalTrack.OFFICE,
            patterns = listOf(
                PatternItem(
                    id = "b1-2-p1",
                    pattern = "You shouldâ€¦",
                    meaning = "Give direct, friendly advice",
                    examples = listOf(
                        "You should take a short walk between meetings.",
                        "You should talk to your manager before the deadline.",
                        "You should back up your files tonight."
                    )
                ),
                PatternItem(
                    id = "b1-2-p2",
                    pattern = "Why don't youâ€¦?",
                    meaning = "Make a gentle, practical suggestion",
                    examples = listOf(
                        "Why don't you try turning off notifications for an hour?",
                        "Why don't you ask Elena to review your slides?",
                        "Why don't you start with the easiest task first?"
                    )
                ),
                PatternItem(
                    id = "b1-2-p3",
                    pattern = "If I were you, I'dâ€¦",
                    meaning = "Put yourself in someone's shoes to give thoughtful advice",
                    examples = listOf(
                        "If I were you, I'd get some rest before tomorrow's presentation.",
                        "If I were you, I'd write down the main points first.",
                        "If I were you, I'd negotiate for flexible hours."
                    )
                )
            ),
            vocabulary = listOf(
                VocabularyItem("overwhelmed", "Having too much to handle at once", "I feel overwhelmed when my inbox is full."),
                VocabularyItem("prioritize", "Decide what is most important first", "Let's prioritize the client report today."),
                VocabularyItem("take a break", "Rest briefly from work", "You've worked for three hoursâ€”take a break!"),
                VocabularyItem("burnout", "Deep exhaustion from too much stress", "Good boundaries help prevent burnout.")
            ),
            situation = "Helping a stressed friend or coworker plan their week and handle a tough decision.",
            warmUpQuestion = "When you have too many tasks at once, how do you usually calm down and get started?",
            drills = listOf(
                DrillItem(
                    id = "b1-2-d1",
                    taskType = TaskType.REPEAT_AFTER_ME,
                    targetPattern = "If I were you, I'dâ€¦",
                    prompt = "Say clearly: If I were you, I'd take a break and finish the report tomorrow.",
                    sampleAnswer = "If I were you, I'd take a break and finish the report tomorrow."
                ),
                DrillItem(
                    id = "b1-2-d2",
                    taskType = TaskType.SENTENCE_TRANSFORM,
                    targetPattern = "Why don't youâ€¦?",
                    prompt = "Rewrite as a gentle suggestion: 'Write a checklist for the morning.'",
                    sampleAnswer = "Why don't you write a checklist for the morning?"
                ),
                DrillItem(
                    id = "b1-2-d3",
                    taskType = TaskType.FIX_THE_MISTAKE,
                    targetPattern = "If I were you, I'dâ€¦",
                    prompt = "Fix this advice sentence aloud:",
                    wrongSentence = "If I am you, I will call the client right now.",
                    hint = "Use 'were' and 'I'd' for hypothetical advice.",
                    sampleAnswer = "If I were you, I'd call the client right now."
                ),
                DrillItem(
                    id = "b1-2-d4",
                    taskType = TaskType.QUICK_QA,
                    targetPattern = "You shouldâ€¦",
                    prompt = "Your friend can't sleep because they drink espresso at 9 PM. Give advice!",
                    sampleAnswer = "You should switch to herbal tea after dinner."
                ),
                DrillItem(
                    id = "b1-2-d5",
                    taskType = TaskType.DEBATE,
                    targetPattern = "If I were you, I'dâ€¦",
                    prompt = "Your partner thinks working late every night proves dedication. Push back kindly with advice.",
                    sampleAnswer = "I understand, but if I were you, I'd protect my sleep so I work smarter."
                ),
                DrillItem(
                    id = "b1-2-d6",
                    taskType = TaskType.ONE_MINUTE_CHALLENGE,
                    targetPattern = "Why don't youâ€¦?",
                    prompt = "Speak for 60 seconds giving advice to someone starting their first remote job.",
                    sampleAnswer = "First, you should set up a quiet desk. Why don't you schedule short video coffee chats with teammates?"
                )
            ),
            rolePlay = RolePlayConfig(
                character = "Jordan",
                characterPersonality = "Hardworking colleague who is nervous about leading their first team meeting",
                situation = "Coffee break before Jordan's big presentation tomorrow.",
                learnerGoal = "Encourage Jordan and give 3 practical suggestions using the target patterns.",
                maxTurns = 8,
                openingLine = "Hey, do you have a minute? I'm leading tomorrow's meeting and I feel completely overwhelmed."
            ),
            finalTask = FinalTask(
                description = "Give clear, empathetic advice using all three advice patterns.",
                successCriteria = listOf(
                    "Use 'You should...'",
                    "Use 'Why don't you...?'",
                    "Use 'If I were you, I'd...'"
                )
            ),
            status = UnitStatus.UNLOCKED,
            estimatedMinutes = 18
        ),
        // B1-3 (Full seed unit)
        LessonUnit(
            id = "B1-3",
            level = CefrLevel.B1,
            orderIndex = 3,
            title = "Making Complaints Politely",
            goalTrack = GoalTrack.TRAVEL,
            patterns = listOf(
                PatternItem(
                    id = "b1-3-p1",
                    pattern = "I'm afraidâ€¦",
                    meaning = "Soften bad news or point out a problem politely",
                    examples = listOf(
                        "I'm afraid my room hasn't been cleaned yet.",
                        "I'm afraid there's been a mistake on this bill.",
                        "I'm afraid the Wi-Fi isn't working on the third floor."
                    )
                ),
                PatternItem(
                    id = "b1-3-p2",
                    pattern = "Would you mindâ€¦?",
                    meaning = "Make a very polite request for action",
                    examples = listOf(
                        "Would you mind checking if another table is free?",
                        "Would you mind bringing a warm cup of soup?",
                        "Would you mind lowering the music a little?"
                    )
                ),
                PatternItem(
                    id = "b1-3-p3",
                    pattern = "I was wondering ifâ€¦",
                    meaning = "Ask for a favor, refund, or change gently",
                    examples = listOf(
                        "I was wondering if we could move to a quieter room.",
                        "I was wondering if you could replace this order.",
                        "I was wondering if a late checkout is possible."
                    )
                )
            ),
            vocabulary = listOf(
                VocabularyItem("receipt", "Paper or digital proof of payment", "Could I check the receipt, please?"),
                VocabularyItem("exchange", "Swap one item for another", "I'd like to exchange this jacket for a medium."),
                VocabularyItem("inconvenience", "A frustrating problem or delay", "Thank you for sorting out the inconvenience."),
                VocabularyItem("resolve", "Fix a problem satisfactorily", "We'd love to resolve this quickly.")
            ),
            situation = "Resolving a noisy hotel room or a mixed-up restaurant order without sounding rude.",
            warmUpQuestion = "Think about a time you got the wrong order or poor service. How did you react?",
            drills = listOf(
                DrillItem(
                    id = "b1-3-d1",
                    taskType = TaskType.REPEAT_AFTER_ME,
                    targetPattern = "I'm afraidâ€¦",
                    prompt = "Say politely: I'm afraid this coffee is lukewarmâ€”could I get a fresh one?",
                    sampleAnswer = "I'm afraid this coffee is lukewarmâ€”could I get a fresh one?"
                ),
                DrillItem(
                    id = "b1-3-d2",
                    taskType = TaskType.SENTENCE_TRANSFORM,
                    targetPattern = "Would you mindâ€¦?",
                    prompt = "Make this blunt request polite: 'Give me a different seat away from the door.'",
                    hint = "Use 'Would you mind + -ing...?'",
                    sampleAnswer = "Would you mind moving us to a seat away from the door?"
                ),
                DrillItem(
                    id = "b1-3-d3",
                    taskType = TaskType.FIX_THE_MISTAKE,
                    targetPattern = "Would you mindâ€¦?",
                    prompt = "Fix this sentence aloud:",
                    wrongSentence = "Would you mind to check the air conditioner in my room?",
                    hint = "Use the -ing form after 'Would you mind'.",
                    sampleAnswer = "Would you mind checking the air conditioner in my room?"
                ),
                DrillItem(
                    id = "b1-3-d4",
                    taskType = TaskType.QUICK_QA,
                    targetPattern = "I was wondering ifâ€¦",
                    prompt = "You received a scratched headphones box from a shop. Ask for a replacement politely.",
                    sampleAnswer = "I was wondering if I could exchange this for an unopened box."
                ),
                DrillItem(
                    id = "b1-3-d5",
                    taskType = TaskType.STORYTELLING,
                    targetPattern = "I'm afraidâ€¦",
                    prompt = "Briefly tell what happened when an order arrived wrong and how you solved it.",
                    sampleAnswer = "I told the waiter, 'I'm afraid I ordered the veggie pasta,' and he brought the right dish right away."
                ),
                DrillItem(
                    id = "b1-3-d6",
                    taskType = TaskType.ONE_MINUTE_CHALLENGE,
                    targetPattern = "I was wondering ifâ€¦",
                    prompt = "Speak for 60 seconds explaining a hotel problem and asking politely for a solution.",
                    sampleAnswer = "Excuse me, I'm afraid the street outside is very loud tonight. I was wondering if there's a quieter room available."
                )
            ),
            rolePlay = RolePlayConfig(
                character = "Claire",
                characterPersonality = "Polite but busy hotel front-desk manager",
                situation = "Your hotel room overlooks construction noise and the shower water is cold.",
                learnerGoal = "Explain both issues politely and ask for a room switch or fix.",
                maxTurns = 8,
                openingLine = "Good evening! Welcome to the Harbor Hotel. How is everything with your room so far?"
            ),
            finalTask = FinalTask(
                description = "Politely explain a service issue and negotiate a fair fix.",
                successCriteria = listOf(
                    "Soften the complaint with 'I'm afraid...'",
                    "Make a polite request with 'Would you mind...?' or 'I was wondering if...'"
                )
            ),
            status = UnitStatus.LOCKED,
            estimatedMinutes = 18
        ),
        // B2 sample unit (locked)
        LessonUnit(
            id = "B2-1",
            level = CefrLevel.B2,
            orderIndex = 1,
            title = "Leading a Project Meeting",
            goalTrack = GoalTrack.OFFICE,
            patterns = listOf(
                PatternItem(
                    id = "b2-p1",
                    pattern = "From my perspectiveâ€¦",
                    meaning = "Introduce a nuanced opinion professionally",
                    examples = listOf(
                        "From my perspective, we should test with five users first.",
                        "From my perspective, timeline risk is the biggest concern.",
                        "From my perspective, a phased launch makes more sense."
                    )
                )
            ),
            vocabulary = listOf(
                VocabularyItem("trade-off", "A balance between two competing goals", "Speed vs. polish is always a trade-off.")
            ),
            situation = "Aligning stakeholders with conflicting priorities.",
            warmUpQuestion = "What makes a team meeting feel productive instead of a waste of time?",
            drills = emptyList(),
            rolePlay = RolePlayConfig(
                character = "Elena",
                characterPersonality = "Pragmatic product lead",
                situation = "Sprint planning meeting.",
                learnerGoal = "Propose a compromise.",
                openingLine = "So, should we ship all features on Friday or split the release?"
            ),
            finalTask = FinalTask("Summarize a clear action plan.", listOf("State one trade-off")),
            status = UnitStatus.LOCKED,
            estimatedMinutes = 20
        ),
        // C1 sample unit (locked)
        LessonUnit(
            id = "C1-1",
            level = CefrLevel.C1,
            orderIndex = 1,
            title = "Persuasive Storytelling",
            goalTrack = GoalTrack.INTERVIEW,
            patterns = listOf(
                PatternItem(
                    id = "c1-p1",
                    pattern = "Had we notâ€¦, we wouldn't haveâ€¦",
                    meaning = "Reflect on critical turning points using inversion",
                    examples = listOf(
                        "Had we not pivoted early, we wouldn't have hit our target.",
                        "Had I not asked for feedback, I wouldn't have caught that flaw.",
                        "Had they waited another week, the window would have closed."
                    )
                )
            ),
            vocabulary = listOf(
                VocabularyItem("turning point", "A moment when a situation changes decisively", "That customer call was our turning point.")
            ),
            situation = "Executive interview panel asking about a high-stakes decision.",
            warmUpQuestion = "Tell me about a risky decision that taught you something counterintuitive.",
            drills = emptyList(),
            rolePlay = RolePlayConfig(
                character = "Marcus",
                characterPersonality = "Thoughtful VP of Engineering",
                situation = "Final-round leadership interview.",
                learnerGoal = "Deliver a structured, reflective story.",
                openingLine = "Walk me through a time when a project looked like it might fail."
            ),
            finalTask = FinalTask("Articulate impact and lessons learned concisely.", listOf("Use one inverted conditional")),
            status = UnitStatus.LOCKED,
            estimatedMinutes = 20
        )
    )
}
