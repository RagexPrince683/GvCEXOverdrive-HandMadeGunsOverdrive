            case "serverSpawnProvider":
                ClassType unitType = load(server.referenceType(), "hmggvcmob.military.EntityMilitaryUnit");
                ObjectReference unitWorld = object(field(player, "field_70170_p/worldObj"));
                Method unitConstructor = unitType.concreteMethodByName("<init>", "(Lnet/minecraft/world/World;)V");
                ObjectReference officer = unitType.newInstance(thread, unitConstructor,
                        Collections.singletonList(unitWorld), ObjectReference.INVOKE_SINGLE_THREADED);
                officer.disableCollection();
                try {
                    Value preset = callStatic(load(unitType, "hmggvcmob.military.UnitPresets"), "get", vm.mirrorOf(args[3]));
                    call(officer, "configure", preset, null, null);
                    call(officer, "func_70012_b/setLocationAndAngles", field(player, "field_70165_t/posX"),
                            field(player, "field_70163_u/posY"),
                            vm.mirrorOf(((DoubleValue)field(player, "field_70161_v/posZ")).value() + 3),
                            vm.mirrorOf(180F), vm.mirrorOf(0F));
                    if (!((BooleanValue)call(unitWorld, "func_72838_d/spawnEntityInWorld", officer)).value())
                        throw new IllegalStateException("Could not spawn the fixture NPC");
                    System.out.println(string(call(object(call(officer, "func_110124_au/getUniqueID")), "toString")));
                } finally { officer.enableCollection(); }
                return;
            case "serverInteractProvider":
                ObjectReference interactionWorld = object(field(player, "field_70170_p/worldObj"));
                ObjectReference entities = object(field(interactionWorld, "field_72996_f/loadedEntityList"));
                ClassType quests = type("hmggvcmob.military.MilitaryQuests");
                for (int i = 0; i < integer(call(entities, "size")); i++) {
                    ObjectReference entity = object(call(entities, "get", vm.mirrorOf(i)));
                    String name = entity.referenceType().name();
                    if (!name.equals("hmggvcmob.military.EntityMilitaryUnit")
                            && !name.equals("hmggvcmob.military.EntityMilitaryTrader")) continue;
                    String id = string(call(object(callStatic(quests, "issuer", entity)), "toString"));
                    if (!args[3].equals(id)) continue;
                    if (args.length > 4) {
                        ObjectReference handler = object(field(player, "field_71135_a/playerNetServerHandler"));
                        call(handler, "func_147364_a/setPlayerLocation", field(entity, "field_70165_t/posX"),
                                field(entity, "field_70163_u/posY"),
                                vm.mirrorOf(((DoubleValue)field(entity, "field_70161_v/posZ")).value() - 2),
                                vm.mirrorOf(0F), vm.mirrorOf(0F));
                    }
                    System.out.println("role=" + string(callStatic(quests, "role", entity))
                            + " faction=" + string(callStatic(quests, "faction", entity))
                            + " permitted=" + callStatic(quests, "permits", player, entity)
                            + " indicator=" + callStatic(quests, "markerState", player, entity)
                            + " interacted=" + call(player, "func_70998_m/interactWith", entity));
                    return;
                }
                throw new IllegalStateException("No loaded provider " + args[3]);

