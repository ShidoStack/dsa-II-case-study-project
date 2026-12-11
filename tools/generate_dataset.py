#!/usr/bin/env python3
"""
Test-data generator for Case Study 204 (Document Search & Information Retrieval).

Creates 20 mixed-topic .txt files:
    database/        -> Group 1 (10 files, loaded at start of the demo)
    database_extra/  -> Group 2 (10 files, added one by one during the demo)

Every topic has its own vocabulary PLUS shared "bridge" words (data, strategy,
technology, policy, history ...) so that multi-keyword AND queries match
several documents. Output is deterministic (fixed seed).

Usage:  python3 tools/generate_dataset.py
"""
import random, os

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

BRIDGE_NOUNS = ["data", "analysis", "strategy", "performance", "technology", "system", "history",
                "growth", "model", "network", "policy", "training", "energy", "society", "experience",
                "research", "innovation", "community", "pressure", "design"]
BRIDGE_ADJ = ["modern", "global", "strategic", "digital", "competitive", "long-term", "emerging",
              "practical", "complex", "reliable"]
GEN_ADJ = ["modern", "traditional", "important", "complex", "successful", "reliable", "practical",
           "remarkable", "challenging", "emerging", "careful", "creative", "strategic", "global",
           "local", "powerful"]
PARTICIPLES = ["reshaped", "influenced", "transformed", "challenged", "redefined", "strengthened",
               "improved", "changed"]
DER_NOUNS = ["technique", "technician", "economy", "economist", "politician", "analyst", "competition",
             "competitor", "innovator", "strategist", "communication", "researcher", "player", "programmer",
             "trainer", "designer", "organiser", "investigator"]
DER_ADJ = ["technical", "economic", "political", "analytical", "competitive", "innovative", "strategic",
           "digital", "educational", "scientific", "historical", "social", "financial", "professional"]
LEADS = ["Moreover,", "In practice,", "As a result,", "Interestingly,", "For example,",
         "In many cases,", "Over time,", "Today,"]

TEMPLATES = [
    "The {A} {N1} often depends on {BA} {B1} and careful {B2}.",
    "In recent years, {N1} and {N2} have {P} the way people think about {B1}.",
    "Experts in {T} argue that {B1} is no longer optional because {N1} now shapes every {N2}.",
    "A well designed {B1} helps {N1} improve {N2} while keeping {B2} under control.",
    "Many observers compare the {A} {N1} with the earlier {N2} to understand how {B1} has changed.",
    "Every {N1} is tied to a {N2}, and a {BA} {B2} makes that connection easier to study.",
    "Students of {T} learn that {N1} is not only about {N2} but also about {B1}.",
    "When {N1} meets {N2}, the result is a more {BA} approach to {B1}.",
    "The history of {N1} shows how {B1} and {B2} grew together.",
    "A single {N1} can change {N2}, yet {B1} remains the deciding factor.",
    "Researchers recorded {B1} around each {N1}, and the {A} {N2} stood out from the rest.",
    "Because of {B1}, the {A} {N1} receives more attention than the {N2}.",
    "A {DA} view of {B1} often differs from a {DA2} view of {N1}.",
    "The {DN} and the {DN2} both shaped how {N1} is understood.",
    "A {DA} {DN} can explain why {N1} and {N2} matter to {B1}.",
    "Every {DA} {DN} learns that {N1} and {B1} depend on each other.",
]

TOPICS = {
 "cricket": dict(label="cricket", nouns="batsman bowler wicket innings captain pitch over stadium umpire fielder partnership tournament spinner boundary".split(), core=[
  "The captain studied the pitch before the toss and chose to bat first.",
  "A patient batsman built the innings slowly while the bowler searched for an early wicket.",
  "Spin bowling often decides matches on a dry pitch in the final overs.",
  "Fielding standards have improved because every team now trains with modern technology and video analysis.",
  "Data analysis helps selectors compare the strike rate and average of each batsman.",
  "The tournament final drew a huge crowd to the stadium and millions of viewers across the world.",
  "A strong partnership between two batsmen can change the direction of a match within a few overs.",
  "Fast bowlers rely on fitness, rhythm and strategy to keep the batsman under pressure."]),
 "football": dict(label="football", nouns="striker goalkeeper midfielder defender penalty league manager tactic formation stadium referee transfer supporter tournament".split(), core=[
  "The manager changed the formation at halftime and the midfielder began to control the match.",
  "A clever striker finds space between defenders and finishes the attack with a calm shot.",
  "The goalkeeper saved a penalty in the final minutes and protected the lead.",
  "Data analysis and video technology now shape every tactic used by top clubs.",
  "Supporters filled the stadium and created an atmosphere that pushed the players forward.",
  "The transfer market rewards young talent but also increases financial pressure on clubs.",
  "A disciplined defender reads the game early and stops the attack before it becomes dangerous.",
  "The league title was decided by team strategy, fitness and consistency across the whole season."]),
 "philosophy": dict(label="philosophy", nouns="reason ethics knowledge consciousness freedom virtue logic truth metaphysics existence morality argument thinker doctrine".split(), core=[
  "Socrates taught that an unexamined life is not worth living and questioned every assumption.",
  "Ethics asks how a person should act and why some choices are considered good.",
  "Logic gives a thinker the tools to test an argument and separate truth from opinion.",
  "Modern philosophy of technology asks whether data and machines change human freedom.",
  "Consciousness remains one of the hardest questions in the study of the mind.",
  "Philosophers have debated the role of the state, justice and individual liberty in society for centuries.",
  "Virtue ethics focuses on character and long-term habits rather than single actions.",
  "History shows that every major doctrine grew out of conflict, curiosity and careful reasoning."]),
 "politics": dict(label="politics", nouns="election parliament minister policy voter constitution coalition campaign democracy opposition ballot government reform party".split(), core=[
  "The government introduced a new policy after a long debate in parliament.",
  "Voters judge a campaign by its promises, its leaders and its record on the economy.",
  "A coalition survives only when every party accepts compromise and shares responsibility.",
  "Democracy depends on fair elections, free media and strong institutions.",
  "Political strategy now uses data analysis to understand what each voter group cares about.",
  "The opposition demanded reform and questioned the budget presented by the finance minister.",
  "The constitution protects the rights of citizens and limits the power of the state.",
  "History shows that public pressure can force even a strong government to change its policy."]),
 "space": dict(label="space research", nouns="rocket orbit satellite astronaut planet telescope galaxy mission spacecraft launch asteroid probe moon universe".split(), core=[
  "The rocket lifted off at dawn and carried the satellite into a stable orbit.",
  "An astronaut trains for years to handle pressure, isolation and complex technology on a mission.",
  "The telescope captured light from a distant galaxy that left its source billions of years ago.",
  "Mars missions depend on energy, careful design and reliable data from every probe.",
  "Space research improved communication, weather forecasting and climate monitoring on Earth.",
  "Engineers tested the spacecraft many times because a single failure can end the whole mission.",
  "The history of space exploration began with simple rockets and grew into a global network of agencies.",
  "Scientists study the asteroid to understand the early history of the planet and the universe."]),
 "health": dict(label="health", nouns="patient doctor hospital vaccine nutrition exercise disease treatment immunity diagnosis medicine nurse wellness symptom".split(), core=[
  "A balanced diet, regular exercise and enough sleep protect the body from disease.",
  "The doctor reviewed the symptoms and ordered a test before confirming the diagnosis.",
  "Vaccines train immunity to recognise a disease before it can spread through society.",
  "Hospitals now use data and digital technology to track each patient and improve treatment.",
  "Nutrition research shows that long-term habits matter more than short diets.",
  "Mental wellness is as important as physical fitness and deserves equal attention.",
  "Sports medicine helps football and cricket players recover from injury and return to training.",
  "Public policy and funding decide how many people can reach a good hospital in time."]),
 "economics": dict(label="economics", nouns="inflation market trade demand supply investment currency budget growth bank tax productivity unemployment consumer".split(), core=[
  "Inflation reduces the value of money and forces households to change their spending.",
  "When demand rises faster than supply, prices usually increase across the market.",
  "A central bank adjusts interest rates to control inflation and support growth.",
  "Trade between countries creates growth but also exposes workers to global competition.",
  "Technology and data analysis have changed how analysts forecast the economy.",
  "The government budget shows how tax revenue is collected and how policy priorities are funded.",
  "Investment in education and infrastructure raises productivity over the long term.",
  "Startups and small firms create jobs, yet they depend on credit and a stable market."]),
 "technology": dict(label="technology", nouns="algorithm software processor internet cloud database network device application programmer sensor robot interface platform".split(), core=[
  "An algorithm is a clear sequence of steps that solves a problem with the available data.",
  "Cloud platforms let companies store a database and run software without owning hardware.",
  "The internet connects billions of devices through a global network of cables and wireless signals.",
  "A programmer tests every application carefully because a small bug can break the whole system.",
  "Artificial intelligence learns patterns from data and now supports search, translation and design.",
  "Sensors and robots help factories improve safety, speed and quality.",
  "Good interface design makes complex technology easy for ordinary people to use.",
  "Security, privacy and reliable infrastructure remain the biggest challenges for every digital platform."]),
 "history": dict(label="history", nouns="empire revolution dynasty war treaty civilization monument archive colony route king battle culture historian".split(), core=[
  "The empire expanded through trade, military strength and a strong administrative system.",
  "A revolution begins when ordinary people lose faith in the government and demand reform.",
  "The treaty ended the war but left many political problems unresolved.",
  "Historians study archives, monuments and letters to understand how a civilization lived.",
  "Trade routes carried goods, religion, technology and ideas between distant cultures.",
  "The industrial revolution changed society by moving energy, labour and money into the factory.",
  "Every dynasty rose through strategy and collapsed through corruption, pressure or weak leaders.",
  "Ancient philosophy and science shaped the thinking of later generations in Europe and Asia."]),
 "climate": dict(label="climate science", nouns="carbon emission glacier ocean forest drought renewable temperature atmosphere pollution flood ecosystem solar season".split(), core=[
  "Rising carbon emissions trap heat in the atmosphere and raise global temperature.",
  "Glaciers are melting faster each year and increasing the level of the ocean.",
  "Solar and wind energy are growing quickly because technology has made them cheaper.",
  "Drought and flood damage farms, homes and the wider economy.",
  "Forests absorb carbon and protect the ecosystem that thousands of species depend on.",
  "Climate policy needs cooperation between governments, companies and communities.",
  "Satellite data helps scientists monitor temperature, ice and pollution from space.",
  "Cities must redesign transport and buildings to reduce pollution and save energy."]),
 # ---------------- Group 2 ----------------
 "cinema": dict(label="cinema", nouns="director actor screenplay scene camera studio audience producer festival soundtrack editor character genre cinematography".split(), core=[
  "The director shaped every scene with careful camera movement and a clear vision.",
  "A strong screenplay gives each character a goal, a conflict and a reason to change.",
  "The soundtrack lifted the emotion of the final scene and stayed with the audience.",
  "Digital technology and computer graphics have changed how a studio builds a fantasy world.",
  "The festival honoured independent films that explored history, politics and identity.",
  "Editors decide the rhythm of a film and often rescue a weak scene.",
  "A sports drama about a cricket captain or a football striker works when the human story matters most.",
  "Streaming platforms use data to decide which genre and story a studio should produce next."]),
 "music": dict(label="music", nouns="melody rhythm guitar concert composer orchestra lyric harmony album singer instrument tempo band studio".split(), core=[
  "A composer builds a melody from rhythm, harmony and silence.",
  "The orchestra rehearsed for weeks before the concert and the audience stood to applaud.",
  "Digital technology lets a singer record an album at home with simple equipment.",
  "Streaming services analyse listening data to recommend a new band to each listener.",
  "A guitar solo can express emotion that words cannot reach.",
  "The history of music shows how culture, trade and religion carried instruments across continents.",
  "Practice, patience and training matter more than talent for a young musician.",
  "Lyrics often reflect politics, love and the struggles of society."]),
 "education": dict(label="education", nouns="teacher student curriculum classroom university exam scholarship lecture syllabus degree library assignment tutor campus".split(), core=[
  "A good teacher explains difficult ideas with simple examples and patient questions.",
  "The curriculum should balance theory, practice and creative thinking.",
  "Students prepare for the exam by solving problems, revising notes and testing their understanding.",
  "Online learning uses technology and data to personalise lessons for each student.",
  "A scholarship opens the door of a university to talented students from poor families.",
  "The library and the laboratory remain the centre of research on every campus.",
  "Education policy decides funding, teacher training and the quality of the classroom.",
  "Programming, algorithm design and data analysis are now taught in many schools."]),
 "startups": dict(label="startups", nouns="founder investor product customer funding venture prototype revenue pitch growth market team accelerator valuation".split(), core=[
  "A founder starts with a problem, builds a prototype and tests it with real customers.",
  "The investor asked about revenue, market size and the strength of the team.",
  "Fast growth requires funding, discipline and a product that people actually need.",
  "Data analysis helps a startup understand customer behaviour and improve its strategy.",
  "Most ventures fail because of weak demand, poor planning or lack of cash.",
  "An accelerator offers training, mentors and a network of investors to young companies.",
  "Technology startups often compete with large firms by moving faster and using the cloud.",
  "A clear pitch explains the problem, the solution, the market and the plan for growth."]),
 "travel": dict(label="travel", nouns="journey passport destination mountain beach hotel tourist itinerary airport village museum guide railway adventure".split(), core=[
  "A careful itinerary saves time and lets a tourist enjoy each destination.",
  "The railway journey through the mountain valley offered quiet villages and wide views.",
  "Every passport and visa must be checked well before the flight leaves the airport.",
  "Local guides explain the history and culture of a museum, temple or old market.",
  "Travel technology now helps people compare hotel prices and plan a journey with a single application.",
  "Tourism supports the economy of many regions but can also increase pollution and pressure on nature.",
  "A beach holiday is relaxing, while a mountain trek tests patience, fitness and training.",
  "Watching a cricket or football match in a foreign stadium is an adventure many travellers remember."]),
 "psychology": dict(label="psychology", nouns="mind behaviour memory emotion therapy personality stress motivation cognition perception habit anxiety experiment therapist".split(), core=[
  "Psychology studies the mind and explains why people think, feel and act in different ways.",
  "Memory is not a perfect recording and changes each time a person recalls an event.",
  "Stress and anxiety affect sleep, attention and long-term health.",
  "A therapist uses conversation and structured therapy to help a patient understand a habit.",
  "Athletes in cricket and football use mental training to handle pressure in a final.",
  "Experiments in cognition show how perception can be shaped by expectation and context.",
  "Philosophy and psychology share old questions about consciousness, freedom and identity.",
  "Researchers now use data and machine learning to study behaviour at large scale."]),
 "law": dict(label="law", nouns="court judge lawyer contract verdict evidence statute justice appeal constitution witness jury plaintiff defendant".split(), core=[
  "A judge listens to the lawyer for each side and weighs the evidence before giving a verdict.",
  "The constitution is the highest law and every statute must respect it.",
  "A contract creates rights and duties that a court can enforce.",
  "The defendant has the right to appeal if the verdict seems unfair.",
  "Digital evidence, privacy and cybercrime have created new questions for modern law.",
  "Justice requires fair procedure, equal treatment and public trust in the court.",
  "Political pressure should never influence a judge or change the policy of the court.",
  "Business law protects startups, investors and customers in the market."]),
 "cybersecurity": dict(label="cybersecurity", nouns="hacker malware firewall encryption password phishing vulnerability breach authentication network attack patch server ransomware".split(), core=[
  "A hacker searches for a vulnerability in software and uses it to enter the network.",
  "Encryption protects data so that only the right person can read it.",
  "Phishing emails trick users into sharing a password or clicking a harmful link.",
  "A firewall filters traffic and blocks suspicious requests before they reach the server.",
  "Regular patch updates close security holes that attackers could use.",
  "A data breach damages trust, invites legal action and costs a company a great deal of money.",
  "Strong authentication combines something a user knows with something a user has.",
  "Machine learning and algorithm based tools help detect an attack earlier than manual review."]),
 "architecture": dict(label="architecture", nouns="building blueprint facade foundation structure arch dome skyscraper architect material column bridge courtyard interior".split(), core=[
  "An architect turns a blueprint into a building that is safe, useful and beautiful.",
  "The foundation carries the load of the structure and must suit the soil.",
  "Ancient arches, domes and columns still influence modern design.",
  "Sustainable material and solar energy help a building reduce pollution.",
  "Digital modelling and data analysis let engineers test a skyscraper before construction starts.",
  "A bridge combines engineering, art and technology to connect two places.",
  "The courtyard and interior of a traditional house keep the rooms cool in summer.",
  "The history of a city is written in its monuments, streets and old walls."]),
 "agriculture": dict(label="agriculture", nouns="farmer harvest soil irrigation crop fertilizer seed tractor livestock monsoon orchard yield pesticide granary".split(), core=[
  "A farmer plans the sowing of each crop according to soil, season and monsoon.",
  "Irrigation brings water to dry land and protects the harvest from drought.",
  "Better seeds and fertilizer have raised yield but also increase cost and pollution.",
  "Sensors, drones and data analysis help modern agriculture use water and energy wisely.",
  "Climate change brings flood, heat and unpredictable rain that threaten the crop.",
  "Government policy on price and trade decides whether a farmer earns a fair income.",
  "The tractor replaced animal labour on large farms and changed rural society.",
  "Organic orchards and healthy soil support the ecosystem and the long-term economy."]),
}

GROUP1 = [("cricket", 3000), ("football", 2200), ("philosophy", 3800), ("politics", 2600),
          ("space", 3400), ("health", 1900), ("economics", 3100), ("technology", 3600),
          ("history", 2400), ("climate", 1600)]
GROUP2 = [("cinema", 2500), ("music", 1800), ("education", 3300), ("startups", 2000),
          ("travel", 3700), ("psychology", 2700), ("law", 1650), ("cybersecurity", 3500),
          ("architecture", 2300), ("agriculture", 3900)]


def lower_first(s):
    return s[0].lower() + s[1:]


def build(topic, target, rng):
    t = TOPICS[topic]
    nouns, core = t["nouns"], t["core"]
    queue = []

    def next_core():
        nonlocal queue
        if not queue:
            queue = core[:]
            rng.shuffle(queue)
        return queue.pop()

    def template_sentence():
        n1, n2 = rng.sample(nouns, 2)
        s = rng.choice(TEMPLATES).format(
            A=rng.choice(GEN_ADJ), BA=rng.choice(BRIDGE_ADJ), N1=n1, N2=n2,
            B1=rng.choice(BRIDGE_NOUNS), B2=rng.choice(BRIDGE_NOUNS),
            P=rng.choice(PARTICIPLES), T=t["label"],
            DA=rng.choice(DER_ADJ), DA2=rng.choice(DER_ADJ),
            DN=rng.choice(DER_NOUNS), DN2=rng.choice(DER_NOUNS))
        if rng.random() < 0.25:
            s = rng.choice(LEADS) + " " + lower_first(s)
        return s

    paragraphs, words = [], 0
    while words < target:
        sents = []
        for _ in range(rng.randint(5, 8)):
            sents.append(next_core() if rng.random() < 0.30 else template_sentence())
        p = " ".join(sents)
        paragraphs.append(p)
        words += len(p.split())
    return "\n\n".join(paragraphs) + "\n", words


def main():
    rng = random.Random(204)
    for folder, group in (("database", GROUP1), ("database_extra", GROUP2)):
        out = os.path.join(ROOT, folder)
        os.makedirs(out, exist_ok=True)
        for name, target in group:
            text, words = build(name, target, rng)
            with open(os.path.join(out, name + ".txt"), "w", encoding="utf-8") as f:
                f.write(text)
            print(f"{folder}/{name}.txt  ~{words} words")


if __name__ == "__main__":
    main()
