    // Deterministic UUIDs use the same portrait encoder as a newly assigned entity.
    private static UUID birth(int seed) {
        return UUID.nameUUIDFromBytes(("port-register:"+seed).getBytes(StandardCharsets.UTF_8));
    }

    private static int record(int seed, String power, String job, int role) {
        return NpcAppearance.portrait(birth(seed), power, role >= 0 || NpcAppearance.outdoors(job));
    }

    private static void identities() throws Exception {
        try (BufferedWriter report = Files.newBufferedWriter(output.resolve("births.tsv"))) {
            report.write("power\tcategory\toccupation\tseed\tshade\ttexture\tpigment\teyes\tbeard\tstyle\that\tclan\tprofile\thead\n");
            int code = 0;
            for (String power : FACTIONS) {
                code++;
                Set<String> cuts = new HashSet<>(), hats = new HashSet<>();
                Map<String,Integer> counts = new HashMap<>();
                int[] weather = climates(power);
                String[] jobs = {"resident","shopkeeper","worker","resident","farmer","professional","mechanic","resident"};
                boolean pig = power.equals("cinder_raiders");
                Wardrobe.Look travel = wardrobe.field("maritime",4,context(147,1),0);
                for (int i=0;i<4096;i++) {
                    int seed = 1000000 + code * 5000 + i;
                    int sex = i % 2;
                    int role = pig ? 0 : -1;
                    String job = pig ? "rifle" : jobs[i/2%jobs.length];
                    int c = context(seed,weather[i/16%weather.length] | i/64%7 << 4 | i/128%2 << 3);
                    int selection = pig ? FieldAppearance.select(power,c,0,0,1+i%5) : 0;
                    Wardrobe.Look garment = pig ? wardrobe.field(power,role,c,selection) : wardrobe.resident(power,job,sex,c,true);
                    int d = record(seed,power,job,role);
                    PopulationLook p = new PopulationLook(d,sex,role,job,garment);
                    int saved = (d << 9 | sex | 7 << 6) >>> 9;
                    int promoted = (d | 5 << 24) & NpcAppearance.PORTRAIT_MASK;
                    if (saved!=d || promoted!=d || NpcAppearance.birthRegion(d)==0)
                        throw new IllegalStateException("Invalid synchronized details "+seed);
                    String style = PopulationLook.STYLES[p.style];
                    String hat = p.hat == 0 && garment.head!=0 ? (garment.headStyle.isEmpty() ? "issued_"+garment.head : garment.headStyle)
                            : PopulationLook.HATS[p.hat];
                    report.write(power+"\t"+sex+"\t"+job+"\t"+seed+"\t"+(pig ? d>>3&7 : p.tone)+"\t"
                            +PopulationLook.TEXTURES[p.texture]+"\t"+p.dye+"\t"+p.iris+"\t"+(pig ? 0 : p.beard)+"\t"+style+"\t"
                            +hat+"\t"+(pig ? p.clan : -1)+"\t"+(seed&7)+"\t"+garment.head+"\n");
                    // Same details in a different faction's clothing, at a deployment with different kit.
                    PopulationLook deployed = new PopulationLook(d,sex,4,"",travel);
                    if (p.complexion!=deployed.complexion || p.texture!=deployed.texture || p.hair!=deployed.hair
                            || p.eyes!=deployed.eyes || p.beard!=deployed.beard || p.clan!=deployed.clan || p.style!=deployed.style)
                        throw new IllegalStateException("Identity drift "+seed);
                    String sexKey = sex + "-";
                    String label = null, group = null;
                    if (i<24) {
                        label = "street-"+i;
                        group = pig ? "expedition" : "street";
                    } else if (p.hat!=0 && hats.add(hat)) {
                        label = "hat-"+hat;
                        group = "headpiece";
                    } else if (p.hat==0 && garment.head==0 && (p.flags(garment)&PopulationLook.CLEAR)!=0
                            && cuts.add(sexKey+style) && counts.getOrDefault(sexKey,0)<9) {
                        label = "hair-"+sexKey+style;
                        counts.merge(sexKey,1,Integer::sum);
                        group = "hair";
                    }
                    if (label!=null) sample(power+"-"+label,style+" / "+hat,power,c,sex,role,seed,selection,job,group);
                }
                // Fixed post controls keep DNA and base service identical across equipment changes.
                for (int sex=0; sex<=1; sex++) {
                    int seed = 1000000+code*5000+16+sex;
                    int ctx = context(seed,weather[0] | 5<<4);
                    for (int role : new int[]{0,1,4}) {
                        int bits = FieldAppearance.select(power,ctx,role,role==1?2:0,2);
                        sample(power+"-posting-"+sex+"-"+role,"posting "+role,power,ctx,sex,role,seed,bits,"rifle","posting");
                    }
                }
            }
        }
    }
