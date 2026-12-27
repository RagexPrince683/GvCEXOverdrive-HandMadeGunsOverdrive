    // Called inside SkinKit's production adapter after Wardrobe.load.
    private static void census() throws Exception {
        try (java.io.BufferedWriter writer = Files.newBufferedWriter(output.resolve("residents.tsv"))) {
            writer.write("faction\tclimate\tplanning\taffluent\tsex\tjob\tseed\trecipe\tparts\tcontext\n");
            String[][] jobs = {{"resident","resident","shopkeeper","farmer"}, 
                {"shopkeeper","mechanic","resident","resident","worker","professional"},
                {"farmer"}, {"worker","mechanic"}, {"shopkeeper","worker"}, {"worker"}, {"resident","shopkeeper","worker"}};
            for (String power: FACTIONS) {
                if (power.equals("cinder_raiders")) continue;
                for (int weather: climates(power)) for (int town=0; town<7; town++) {
                    for (String job: jobs[town]) for (int sex=0; sex<=1; sex++) for (int tier=0;tier<=1;tier++) {
                        for (int i=0;i<64;i++) {
                            int seed = (i+1)*223 + (town*31 + weather)*271 + sex*43;
                            int low = weather|(tier<<3)|(town<<4)|(town==6?128:0);
                            int ctx = context(seed,low)|((i%9)<<8);
                            Wardrobe.Look chosen = wardrobe.resident(power,job,sex,ctx,true);
                            writer.write(power+"\t"+CLIMATES[weather]+"\t"+town+"\t"+tier+"\t"+sex+"\t"+job
                                +"\t"+seed+"\t"+chosen.direction+"\t"+String.join(" ",chosen.pieces)+"\t"+ctx+"\n");
                        }
                    }
                }
            }
        }
    }

    private static void cultures() throws Exception {
        java.util.List<String> lines = Files.readAllLines(output.resolveSibling("plan.tsv"));
        // Find native contexts for the full garment book. The controls are selected
        // by Wardrobe.resident, not by forcing a Look or recolouring a raw atlas.
        Map<String,String[]> individuals = new LinkedHashMap<>();
        try (java.io.BufferedReader raw = Files.newBufferedReader(output.resolve("residents.tsv"))) {
            raw.readLine();
            for (String line; (line=raw.readLine())!=null;) {
                String[] person = line.split("\t");
                if (person[7].startsWith("local_")) individuals.putIfAbsent(person[7],person);
            }
        }
        for (String[] person: individuals.values()) {
            String faction=person[0];
            int seed=Integer.parseInt(person[6]), sex=Integer.parseInt(person[4]);
            int c = Integer.parseInt(person[9]);
            sample("cut-"+person[7].substring(6),person[7].substring(6),faction,c,sex,
                   -1,seed,0,person[5],"construction");
            if (!person[7].equals(last.get("direction"))) throw new IllegalStateException("Unmatched selection "+person[7]);
        }
        for (String line:lines) {
            String[] row = line.split("\t");
            String id=row[0], code=row[1], job=row[2];
            int context=Integer.parseInt(row[3]), category=Integer.parseInt(row[4]), role=Integer.parseInt(row[5]), seed=Integer.parseInt(row[6]);
            int rank=role==1?2:0;
            int bits=role>=0 && role<5 ? FieldAppearance.select(code,context,role,rank,seed%5+1) : 0;
            String activity=role == 7 ? "medical" : role == 10 ? "weapons" : role == 5 ? "logistics" : job;
            sample(id,job,code,context,category,role,seed,bits,activity,"wardrobe");
        }
    }
