package com.example.intelligence

data class KnowledgeEntry(
    val id: String,
    val domain: String,
    val title: String,
    val formula: String?,
    val summary: String,
    val details: String,
    val tags: List<String>,
    val verified: Boolean = true
)

object KnowledgeDatabase {
    val domains: List<String> = listOf(
        "All",
        "Mathematics",
        "Algebra",
        "Geometry",
        "Calculus",
        "Physics",
        "Chemistry",
        "Biology",
        "Astronomy",
        "Computer Science",
        "Engineering",
        "World History",
        "Ancient Civilizations",
        "Geography",
        "General Science"
    )

    val entries: List<KnowledgeEntry> = listOf(
        // Mathematics & Algebra
        KnowledgeEntry(
            id = "math_pyth",
            domain = "Geometry",
            title = "Pythagorean Theorem",
            formula = "a² + b² = c²",
            summary = "In a right-angled triangle, the square of the hypotenuse equals the sum of the squares of the other two sides.",
            details = "Used extensively in trigonometry, Euclidean distance (d = √((x₂-x₁)² + (y₂-y₁)²)), architecture, and 3D vector norms.",
            tags = listOf("pythagoras", "triangle", "hypotenuse", "geometry", "distance")
        ),
        KnowledgeEntry(
            id = "math_quad",
            domain = "Algebra",
            title = "Quadratic Formula",
            formula = "x = (-b ± √(b² - 4ac)) / (2a)",
            summary = "Solves any quadratic equation ax² + bx + c = 0 where a ≠ 0.",
            details = "The discriminant Δ = b² - 4ac determines roots: Δ > 0 gives two real roots, Δ = 0 gives one repeated root, Δ < 0 gives complex conjugate roots.",
            tags = listOf("quadratic", "algebra", "roots", "equation", "discriminant")
        ),
        KnowledgeEntry(
            id = "math_euler",
            domain = "Mathematics",
            title = "Euler's Identity",
            formula = "e^(iπ) + 1 = 0",
            summary = "Connects five fundamental mathematical constants: e, i, π, 1, and 0.",
            details = "Derived from Euler's formula e^(ix) = cos(x) + i·sin(x) evaluated at x = π. Central to signal processing and quantum mechanics.",
            tags = listOf("euler", "complex", "pi", "identity", "mathematics")
        ),
        KnowledgeEntry(
            id = "geo_circle",
            domain = "Geometry",
            title = "Circle Area & Circumference",
            formula = "A = πr²  |  C = 2πr",
            summary = "Fundamental properties of a circle with radius r and π ≈ 3.14159265.",
            details = "Sphere volume is V = (4/3)πr³ and surface area is A = 4πr². Cylinder volume is V = πr²h.",
            tags = listOf("circle", "sphere", "area", "circumference", "pi", "radius")
        ),
        KnowledgeEntry(
            id = "calc_deriv",
            domain = "Calculus",
            title = "Fundamental Theorem of Calculus & Power Rule",
            formula = "d/dx [xⁿ] = n·xⁿ⁻¹  |  ∫ xⁿ dx = xⁿ⁺¹/(n+1) + C (n ≠ -1)",
            summary = "Links differentiation (instantaneous rate of change) and integration (accumulated area under a curve).",
            details = "If F'(x) = f(x), then ∫[a to b] f(x)dx = F(b) - F(a). Essential for velocity, acceleration, optimization, and physics.",
            tags = listOf("calculus", "derivative", "integral", "rate", "power rule")
        ),
        // Physics
        KnowledgeEntry(
            id = "phys_newton2",
            domain = "Physics",
            title = "Newton's Second Law of Motion",
            formula = "F = m · a",
            summary = "Net force acting on an object equals its mass multiplied by its acceleration.",
            details = "SI unit of force is the Newton (N = kg·m/s²). First law describes inertia; third law states every action has an equal and opposite reaction.",
            tags = listOf("newton", "force", "mass", "acceleration", "motion", "laws")
        ),
        KnowledgeEntry(
            id = "phys_relativity",
            domain = "Physics",
            title = "Mass-Energy Equivalence",
            formula = "E = m · c²",
            summary = "Einstein's special relativity relation showing mass and energy are interchangeable.",
            details = "Speed of light c = 299,792,458 m/s. Even small masses convert to immense energy in nuclear fusion and fission.",
            tags = listOf("einstein", "relativity", "energy", "mass", "light", "speed")
        ),
        KnowledgeEntry(
            id = "phys_ohm",
            domain = "Physics",
            title = "Ohm's Law & Electrical Power",
            formula = "V = I · R  |  P = V · I",
            summary = "Voltage across an ideal conductor equals current times resistance.",
            details = "Measured in Volts (V), Amperes (I), Ohms (R), and Watts (P). Fundamental for circuit design and power electronics.",
            tags = listOf("ohm", "voltage", "current", "resistance", "electricity", "circuit")
        ),
        KnowledgeEntry(
            id = "phys_gravity",
            domain = "Physics",
            title = "Universal Gravitation",
            formula = "F = G · (m₁ · m₂) / r²",
            summary = "Gravitational attraction between two masses decreases with the square of their separation.",
            details = "G ≈ 6.674 × 10⁻¹¹ N·m²/kg². On Earth's surface, gravitational acceleration g ≈ 9.80665 m/s².",
            tags = listOf("gravity", "gravitation", "newton", "orbit", "earth")
        ),
        // Chemistry
        KnowledgeEntry(
            id = "chem_ideal_gas",
            domain = "Chemistry",
            title = "Ideal Gas Law",
            formula = "P · V = n · R · T",
            summary = "Relates pressure (P), volume (V), moles (n), gas constant (R = 8.314 J/mol·K), and absolute temperature (T in Kelvin).",
            details = "Combines Boyle's, Charles's, and Avogadro's laws. Water's molar mass is 18.015 g/mol; Avogadro's number is 6.022 × 10²³ mol⁻¹.",
            tags = listOf("chemistry", "gas", "pressure", "mole", "avogadro", "temperature")
        ),
        KnowledgeEntry(
            id = "chem_ph",
            domain = "Chemistry",
            title = "pH Scale & Water Ionization",
            formula = "pH = -log₁₀[H⁺]",
            summary = "Measures acidity or alkalinity from 0 (strong acid) through 7 (neutral pure water at 25°C) to 14 (strong base).",
            details = "Each whole pH step represents a tenfold change in hydrogen ion concentration.",
            tags = listOf("ph", "acid", "base", "water", "chemistry")
        ),
        // Biology
        KnowledgeEntry(
            id = "bio_dna",
            domain = "Biology",
            title = "DNA Double Helix & Central Dogma",
            formula = "DNA → RNA → Protein",
            summary = "Genetic information is stored in DNA base pairs (A-T, G-C), transcribed to mRNA, and translated into proteins by ribosomes.",
            details = "Humans have 46 chromosomes (23 pairs). Mitochondria generate cellular ATP via aerobic respiration: C₆H₁₂O₆ + 6O₂ → 6CO₂ + 6H₂O + ATP.",
            tags = listOf("dna", "rna", "protein", "cell", "mitochondria", "biology", "genetics")
        ),
        KnowledgeEntry(
            id = "bio_photo",
            domain = "Biology",
            title = "Photosynthesis",
            formula = "6CO₂ + 6H₂O + Light → C₆H₁₂O₆ + 6O₂",
            summary = "Plants, algae, and cyanobacteria convert solar energy into chemical glucose using chlorophyll.",
            details = "Occurs in chloroplasts via light-dependent reactions (thylakoids) and the Calvin cycle (stroma).",
            tags = listOf("photosynthesis", "plant", "oxygen", "chlorophyll", "glucose")
        ),
        // Astronomy
        KnowledgeEntry(
            id = "astro_solar",
            domain = "Astronomy",
            title = "Solar System & Orbital Mechanics",
            formula = "T² ∝ a³ (Kepler's Third Law)",
            summary = "8 planets orbit the Sun: Mercury, Venus, Earth, Mars, Jupiter, Saturn, Uranus, Neptune.",
            details = "1 Astronomical Unit (AU) ≈ 149.6 million km (Earth-Sun distance). 1 Light Year ≈ 9.461 × 10¹² km. Milky Way contains ~100–400 billion stars.",
            tags = listOf("solar system", "planets", "kepler", "sun", "galaxy", "astronomy", "space")
        ),
        // Computer Science
        KnowledgeEntry(
            id = "cs_complexity",
            domain = "Computer Science",
            title = "Algorithm Time Complexity (Big-O)",
            formula = "O(1) < O(log n) < O(n) < O(n log n) < O(n²) < O(2ⁿ)",
            summary = "Describes upper-bound growth rate of execution time or memory relative to input size n.",
            details = "Hash table lookup averages O(1); binary search is O(log n); merge sort/quicksort average O(n log n). TCP/IP, HTTP, SQL, and neural networks form modern computing.",
            tags = listOf("big o", "algorithm", "complexity", "sorting", "binary search", "coding")
        ),
        // Engineering
        KnowledgeEntry(
            id = "eng_stress",
            domain = "Engineering",
            title = "Stress, Strain & Young's Modulus",
            formula = "σ = F / A  |  E = σ / ε",
            summary = "Stress (σ) is internal force per unit area; strain (ε) is relative deformation; Young's modulus (E) measures stiffness.",
            details = "Critical in aerospace, structural beams, bridges, and mechanical CAD prototyping.",
            tags = listOf("stress", "strain", "engineering", "modulus", "mechanics", "materials")
        ),
        // World History & Ancient Civilizations
        KnowledgeEntry(
            id = "hist_ancient",
            domain = "Ancient Civilizations",
            title = "Cradles of Civilization",
            formula = null,
            summary = "Mesopotamia (Sumer/Babylon ~3500 BCE), Ancient Egypt (~3100 BCE), Indus Valley (Harappa & Mohenjo-daro ~2600 BCE), and Shang China.",
            details = "Introduced cuneiform & hieroglyphic writing, planned urban drainage in Mohenjo-daro, bronze metallurgy, irrigation, and codified law (Code of Hammurabi).",
            tags = listOf("indus", "mohenjo", "egypt", "mesopotamia", "ancient", "civilization", "history")
        ),
        KnowledgeEntry(
            id = "hist_world",
            domain = "World History",
            title = "Key Global Eras & Revolutions",
            formula = null,
            summary = "Classical Antiquity → Islamic Golden Age (algebra, optics, medicine) → Renaissance → Industrial Revolution → Digital Age.",
            details = "Al-Khwarizmi pioneered algebra (9th century); Gutenberg printing press (1440) accelerated literacy; steam & electricity reshaped industry; transistors (1947) birthed computing.",
            tags = listOf("history", "industrial", "renaissance", "golden age", "algebra", "world")
        ),
        // Geography
        KnowledgeEntry(
            id = "geo_earth",
            domain = "Geography",
            title = "Earth Continents, Oceans & Atmosphere",
            formula = "78% N₂ · 21% O₂ · 0.93% Ar · 0.04% CO₂",
            summary = "Earth has 7 continents and 5 oceans (Pacific, Atlantic, Indian, Southern, Arctic), with 71% water coverage.",
            details = "Equatorial circumference ≈ 40,075 km. Highest peak: Mount Everest (8,848.86 m); deepest trench: Mariana Trench (~10,984 m).",
            tags = listOf("earth", "continents", "oceans", "everest", "atmosphere", "geography")
        ),
        // General Science
        KnowledgeEntry(
            id = "sci_thermo",
            domain = "General Science",
            title = "Laws of Thermodynamics",
            formula = "ΔU = Q - W",
            summary = "Energy is conserved (1st Law), entropy in an isolated system never decreases (2nd Law), and absolute zero (0 K = -273.15°C) cannot be reached in finite steps (3rd Law).",
            details = "Explains heat engines, refrigeration, chemical spontaneity (ΔG = ΔH - TΔS), and arrow of time.",
            tags = listOf("thermodynamics", "entropy", "heat", "energy", "kelvin", "science")
        )
    )

    fun search(query: String, domain: String = "All"): List<KnowledgeEntry> {
        val q = query.trim().lowercase()
        val domainFiltered = if (domain == "All") entries else entries.filter { it.domain.equals(domain, ignoreCase = true) }
        if (q.isBlank()) return domainFiltered

        val tokens = q.split(Regex("\\s+")).filter { it.length >= 2 }
        return domainFiltered
            .map { entry ->
                val haystack = "${entry.title} ${entry.domain} ${entry.summary} ${entry.details} ${entry.tags.joinToString(" ")}".lowercase()
                val score = tokens.count { haystack.contains(it) } +
                    (if (entry.title.lowercase().contains(q)) 4 else 0) +
                    (if (entry.tags.any { it.contains(q) }) 3 else 0)
                entry to score
            }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
            .map { it.first }
    }
}
