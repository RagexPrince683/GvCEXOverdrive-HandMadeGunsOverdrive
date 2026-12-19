            case "clientDismiss":
                ObjectReference owner = object(field(minecraft, "field_71439_g/thePlayer"));
                call(owner, "func_71053_j/closeScreen");
                return;
            case "clientAtlas":
                callStatic(load(minecraft.referenceType(), "hmggvcmob.military.client.TerritoryAtlasScreen"),
                        "open", vm.mirrorOf(0));
                return;

            case "clientJourneyMap":
                ClassType journeyMap = load(minecraft.referenceType(), "journeymap.client.JourneymapClient");
                ObjectReference mapClient = object(callStatic(journeyMap, "getInstance"));
                ObjectReference mapConfig = object(call(mapClient, "getCoreProperties"));
                ClassType versionHolder = load(journeyMap, "journeymap.common.Journeymap");
                Value currentVersion = call(object(stat(versionHolder, "JM_VERSION")), "toString");
                call(object(field(mapConfig, "splashViewed")), "set", currentVersion);
                ClassType fullscreen = load(minecraft.referenceType(), "journeymap.client.ui.fullscreen.Fullscreen");
                ObjectReference mapScreen = fullscreen.newInstance(thread,
                        fullscreen.concreteMethodByName("<init>", "()V"), Collections.emptyList(), ObjectReference.INVOKE_SINGLE_THREADED);
                mapScreen.disableCollection();
                try {
                    call(minecraft, "func_147108_a/displayGuiScreen", mapScreen);
                    call(mapScreen, "centerOn", vm.mirrorOf(Double.parseDouble(args[2])), vm.mirrorOf(Double.parseDouble(args[3])));
                } finally { mapScreen.enableCollection(); }
                return;
