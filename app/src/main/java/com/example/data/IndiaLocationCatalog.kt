package com.example.data

object IndiaLocationCatalog {

    private val maharashtraDistrictTehsils: Map<String, List<String>> = linkedMapOf(
        "Ahmednagar" to listOf("Akole", "Jamkhed", "Karjat", "Kopargaon", "Nagar", "Nevasa", "Parner", "Pathardi", "Rahata", "Rahuri", "Sangamner", "Shevgaon", "Shrigonda", "Shrirampur"),
        "Akola" to listOf("Akola", "Akot", "Balapur", "Barshitakli", "Murtizapur", "Patur", "Telhara"),
        "Amravati" to listOf("Achalpur", "Amravati", "Anjangaon Surji", "Bhatkuli", "Chandur Railway", "Chandurbazar", "Chikhaldara", "Daryapur", "Dhamangaon Railway", "Dharni", "Morshi", "Nandgaon Khandeshwar", "Teosa", "Warud"),
        "Beed" to listOf("Ambejogai", "Ashti", "Beed", "Dharur", "Georai", "Kaij", "Majalgaon", "Parli", "Patoda", "Shirur Kasar", "Wadwani"),
        "Bhandara" to listOf("Bhandara", "Lakhandur", "Lakhani", "Mohadi", "Pauni", "Sakoli", "Tumsar"),
        "Buldhana" to listOf("Buldhana", "Chikhli", "Deulgaon Raja", "Jalgaon Jamod", "Khamgaon", "Lonar", "Malkapur", "Mehkar", "Motala", "Nandura", "Sangrampur", "Shegaon", "Sindkhed Raja"),
        "Chandrapur" to listOf("Ballarpur", "Bhadravati", "Brahmapuri", "Chandrapur", "Chimur", "Gondpipri", "Jiwati", "Korpana", "Mul", "Nagbhid", "Pombhurna", "Rajura", "Saoli", "Sindewahi", "Warora"),
        "Chhatrapati Sambhajinagar" to listOf("Chhatrapati Sambhajinagar", "Gangapur", "Kannad", "Khuldabad", "Paithan", "Phulambri", "Sillod", "Soegaon", "Vaijapur"),
        "Dharashiv" to listOf("Bhum", "Dharashiv", "Kalamb", "Lohara", "Omarga", "Paranda", "Tuljapur", "Washi"),
        "Dhule" to listOf("Dhule", "Sakri", "Shirpur", "Sindkheda"),
        "Gadchiroli" to listOf("Aheri", "Armori", "Bhamragad", "Chamorshi", "Desaiganj", "Dhanora", "Etapalli", "Gadchiroli", "Korchi", "Kurkheda", "Mulchera", "Sironcha"),
        "Gondia" to listOf("Amgaon", "Arjuni Morgaon", "Deori", "Gondia", "Goregaon", "Sadak Arjuni", "Salekasa", "Tirora"),
        "Hingoli" to listOf("Aundha Nagnath", "Basmath", "Hingoli", "Kalamnuri", "Sengaon"),
        "Jalgaon" to listOf("Amalner", "Bhadgaon", "Bhusawal", "Bodwad", "Chalisgaon", "Chopda", "Dharangaon", "Erandol", "Jalgaon", "Jamner", "Muktainagar", "Pachora", "Parola", "Raver", "Yawal"),
        "Jalna" to listOf("Ambad", "Badnapur", "Bhokardan", "Ghansawangi", "Jafrabad", "Jalna", "Mantha", "Partur"),
        "Kolhapur" to listOf("Ajra", "Bavda", "Bhudargad", "Chandgad", "Gadhinglaj", "Hatkanangle", "Kagal", "Karveer", "Panhala", "Radhanagari", "Shahuwadi", "Shirol"),
        "Latur" to listOf("Ahmadpur", "Ausa", "Chakur", "Deoni", "Jalkot", "Latur", "Nilanga", "Renapur", "Shirur Anantpal", "Udgir"),
        "Mumbai City" to listOf("Mumbai City"),
        "Mumbai Suburban" to listOf("Andheri", "Borivali", "Kurla"),
        "Nagpur" to listOf("Bhiwapur", "Hingna", "Kalameshwar", "Kamptee", "Katol", "Kuhi", "Mauda", "Nagpur Rural", "Nagpur Urban", "Narkhed", "Parseoni", "Ramtek", "Saoner", "Umred"),
        "Nanded" to listOf("Ardhapur", "Bhokar", "Biloli", "Deglur", "Dharmabad", "Hadgaon", "Himayatnagar", "Kandhar", "Kinwat", "Loha", "Mahur", "Mudkhed", "Mukhed", "Naigaon", "Nanded", "Umri"),
        "Nandurbar" to listOf("Akkalkuwa", "Akrani", "Nandurbar", "Navapur", "Shahada", "Taloda"),
        "Nashik" to listOf("Baglan", "Chandwad", "Deola", "Dindori", "Igatpuri", "Kalwan", "Malegaon", "Nandgaon", "Nashik", "Niphad", "Peth", "Sinnar", "Surgana", "Trimbakeshwar", "Yeola"),
        "Palghar" to listOf("Dahanu", "Jawhar", "Mokhada", "Palghar", "Talasari", "Vasai", "Vikramgad", "Wada"),
        "Parbhani" to listOf("Gangakhed", "Jintur", "Manwath", "Palam", "Parbhani", "Pathri", "Purna", "Sailu", "Sonpeth"),
        "Pune" to listOf("Ambegaon", "Baramati", "Bhor", "Daund", "Haveli", "Indapur", "Junnar", "Khed", "Maval", "Mulshi", "Pune City", "Purandar", "Shirur", "Velhe"),
        "Raigad" to listOf("Alibag", "Karjat", "Khalapur", "Mahad", "Mangaon", "Mhasla", "Murud", "Panvel", "Pen", "Poladpur", "Roha", "Shrivardhan", "Sudhagad", "Tala", "Uran"),
        "Ratnagiri" to listOf("Chiplun", "Dapoli", "Guhagar", "Khed", "Lanja", "Mandangad", "Rajapur", "Ratnagiri", "Sangameshwar"),
        "Sangli" to listOf("Atpadi", "Jath", "Kadegaon", "Kavathemahankal", "Khanapur", "Miraj", "Palus", "Shirala", "Tasgaon", "Walwa"),
        "Satara" to listOf("Jaoli", "Karad", "Khandala", "Khatav", "Koregaon", "Mahabaleshwar", "Man", "Patan", "Phaltan", "Satara", "Wai"),
        "Sindhudurg" to listOf("Devgad", "Dodamarg", "Kankavli", "Kudal", "Malvan", "Sawantwadi", "Vaibhavwadi", "Vengurla"),
        "Solapur" to listOf("Akkalkot", "Barshi", "Karmala", "Madha", "Malshiras", "Mangalvedhe", "Mohol", "Pandharpur", "Sangole", "Solapur North", "Solapur South"),
        "Thane" to listOf("Ambernath", "Bhiwandi", "Kalyan", "Murbad", "Shahapur", "Thane", "Ulhasnagar"),
        "Wardha" to listOf("Arvi", "Ashti", "Deoli", "Hinganghat", "Karanja", "Samudrapur", "Seloo", "Wardha"),
        "Washim" to listOf("Karanja", "Malegaon", "Mangrulpir", "Manora", "Risod", "Washim"),
        "Yavatmal" to listOf("Arni", "Babhulgaon", "Darwha", "Digras", "Ghatanji", "Kalamb", "Kelapur", "Mahagaon", "Maregaon", "Ner", "Pusad", "Ralegaon", "Umarkhed", "Wani", "Yavatmal", "Zari Jamani")
    )

    private val majorDistrictsByState: Map<String, List<String>> = mapOf(
        "maharashtra" to maharashtraDistrictTehsils.keys.toList(),
        "karnataka" to listOf("Bagalkot", "Ballari", "Belagavi", "Bengaluru Rural", "Bengaluru Urban", "Bidar", "Chikkamagaluru", "Dakshina Kannada", "Davanagere", "Dharwad", "Gadag", "Hassan", "Haveri", "Kalaburagi", "Kolara", "Mandya", "Mysuru", "Raichur", "Shivamogga", "Tumakuru", "Udupi", "Vijayapura", "Yadgir"),
        "gujarat" to listOf("Ahmedabad", "Amreli", "Anand", "Banaskantha", "Bharuch", "Bhavnagar", "Dahod", "Gandhinagar", "Jamnagar", "Junagadh", "Kheda", "Kutch", "Mehsana", "Morbi", "Navsari", "Patan", "Porbandar", "Rajkot", "Sabarkantha", "Surat", "Surendranagar", "Vadodara", "Valsad"),
        "madhya pradesh" to listOf("Betul", "Bhopal", "Burhanpur", "Chhindwara", "Dewas", "Dhar", "Gwalior", "Hoshangabad", "Indore", "Jabalpur", "Khandwa", "Khargone", "Mandsaur", "Neemuch", "Ratlam", "Rewa", "Sagar", "Satna", "Sehore", "Seoni", "Ujjain", "Vidisha"),
        "telangana" to listOf("Adilabad", "Bhadradri Kothagudem", "Hyderabad", "Jagtial", "Kamareddy", "Karimnagar", "Khammam", "Mahabubnagar", "Medak", "Nalgonda", "Nizamabad", "Rangareddy", "Sangareddy", "Siddipet", "Suryapet", "Warangal"),
        "andhra pradesh" to listOf("Anantapur", "Chittoor", "East Godavari", "Guntur", "Kadapa", "Krishna", "Kurnool", "Nellore", "Prakasam", "Srikakulam", "Visakhapatnam", "Vizianagaram", "West Godavari"),
        "rajasthan" to listOf("Ajmer", "Alwar", "Banswara", "Barmer", "Bharatpur", "Bhilwara", "Bikaner", "Bundi", "Chittorgarh", "Churu", "Dausa", "Hanumangarh", "Jaipur", "Jaisalmer", "Jalore", "Jhalawar", "Jhunjhunu", "Jodhpur", "Kota", "Nagaur", "Pali", "Sikar", "Sri Ganganagar", "Udaipur"),
        "uttar pradesh" to listOf("Agra", "Aligarh", "Ayodhya", "Bareilly", "Bijnor", "Bulandshahr", "Ghaziabad", "Gorakhpur", "Jhansi", "Kanpur Nagar", "Lucknow", "Mathura", "Meerut", "Moradabad", "Muzaffarnagar", "Prayagraj", "Saharanpur", "Varanasi"),
        "goa" to listOf("North Goa", "South Goa"),
        "chhattisgarh" to listOf("Balod", "Bastar", "Bilaspur", "Dhamtari", "Durg", "Janjgir-Champa", "Korba", "Mahasamund", "Raigarh", "Raipur", "Rajnandgaon", "Surguja"),
        "tamil nadu" to listOf("Chennai", "Coimbatore", "Cuddalore", "Dindigul", "Erode", "Kanchipuram", "Kanyakumari", "Madurai", "Namakkal", "Salem", "Thanjavur", "Tiruchirappalli", "Tirunelveli", "Tiruppur", "Vellore", "Villupuram"),
        "punjab" to listOf("Amritsar", "Bathinda", "Ferozepur", "Gurdaspur", "Hoshiarpur", "Jalandhar", "Ludhiana", "Moga", "Patiala", "Sangrur"),
        "haryana" to listOf("Ambala", "Bhiwani", "Faridabad", "Gurugram", "Hisar", "Jind", "Karnal", "Kurukshetra", "Panipat", "Rohtak", "Sirsa", "Sonipat", "Yamunanagar"),
        "bihar" to listOf("Araria", "Aurangabad", "Begusarai", "Bhagalpur", "Darbhanga", "Gaya", "Muzaffarpur", "Nalanda", "Patna", "Purnia", "Rohtas", "Samastipur", "Saran", "Vaishali"),
        "west bengal" to listOf("Bankura", "Bardhaman", "Birbhum", "Cooch Behar", "Darjeeling", "Hooghly", "Howrah", "Jalpaiguri", "Kolkata", "Malda", "Murshidabad", "Nadia", "North 24 Parganas", "Paschim Medinipur", "Purulia", "South 24 Parganas")
    )

    private fun normalizeKey(raw: String): String {
        val clean = raw.trim()
        val paren = clean.indexOf('(')
        val english = if (paren > 0) clean.substring(0, paren).trim() else clean
        return english.lowercase()
    }

    fun districtsFor(state: String, extraSavedDistricts: List<String> = emptyList()): List<String> {
        val key = normalizeKey(state)
        val builtIn = if (key.isEmpty()) {
            majorDistrictsByState.values.flatten()
        } else {
            majorDistrictsByState[key].orEmpty()
        }
        return (builtIn + extraSavedDistricts)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
            .sortedBy { it.lowercase() }
    }

    fun tehsilsFor(district: String, extraSavedTehsils: List<String> = emptyList()): List<String> {
        val key = normalizeKey(district)
        val builtIn = if (key.isEmpty()) {
            maharashtraDistrictTehsils.values.flatten()
        } else {
            maharashtraDistrictTehsils.entries.firstOrNull {
                it.key.equals(key, ignoreCase = true)
            }?.value.orEmpty()
        }
        return (builtIn + extraSavedTehsils)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
            .sortedBy { it.lowercase() }
    }

    fun villagesFromSaved(extraSavedVillages: List<String>): List<String> {
        return extraSavedVillages
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
            .sortedBy { it.lowercase() }
    }
}
