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

            case "clientPage":
                ObjectReference pageSettings = object(field(minecraft, "field_71474_y/gameSettings"));
                Field scaleSetting = pageSettings.referenceType().fieldByName("field_74335_Z");
                if (scaleSetting == null) scaleSetting = pageSettings.referenceType().fieldByName("guiScale");
                pageSettings.setValue(scaleSetting, vm.mirrorOf(Integer.parseInt(args[5])));
                call(proxy, "openJournal", vm.mirrorOf(args[2]), vm.mirrorOf(args[3]), vm.mirrorOf(args[4]));
                if (args.length > 6) {
                    ObjectReference pageScreen = object(field(minecraft, "field_71462_r/currentScreen"));
                    call(pageScreen, "select", callStatic(type("java.util.UUID"), "fromString", vm.mirrorOf(args[6])));
                }
                return;
            case "clientDialogue":
                ObjectReference dialogue = object(field(minecraft, "field_71462_r/currentScreen"));
                if (dialogue == null || !dialogue.referenceType().name().endsWith(".DialogueScreen"))
                    throw new IllegalStateException("Expected dialogue, got " + dialogue);
                ObjectReference scene = object(field(dialogue, "scene"));
                ObjectReference choices = object(field(scene, "options"));
                if (args.length == 2) {
                    System.out.println(string(field(scene, "title")) + " " + string(call(choices, "toString")));
                    return;
                }
                ObjectReference buttons = object(field(dialogue, "field_146292_n/buttonList"));
                for (int i = 0; i < integer(call(buttons, "size")); i++) {
                    ObjectReference button = object(call(buttons, "get", vm.mirrorOf(i)));
                    if (integer(field(button, "field_146127_k/id")) != Integer.parseInt(args[2])) continue;
                    call(dialogue, "func_146284_a/actionPerformed", button);
                    return;
                }
                throw new IllegalStateException("Choice is not visible " + string(call(choices, "toString")));
            case "clientIntro":
                ClassType military = load(minecraft.referenceType(), "hmggvcmob.military.MilitaryNetwork");
                callStatic(military, "request", vm.mirrorOf(-16), vm.mirrorOf(33), vm.mirrorOf(0));
                return;
            case "clientLook":
                ObjectReference cameraPlayer = object(field(minecraft, "field_71439_g/thePlayer"));
                Field yaw = cameraPlayer.referenceType().fieldByName("field_70177_z");
                Field pitch = cameraPlayer.referenceType().fieldByName("field_70125_A");
                cameraPlayer.setValue(yaw, vm.mirrorOf(Float.parseFloat(args[2])));
                cameraPlayer.setValue(pitch, vm.mirrorOf(Float.parseFloat(args[3])));
                return;
            case "clientResize":
                ClassType display = type("org.lwjgl.opengl.Display");
                ClassType mode = load(display, "org.lwjgl.opengl.DisplayMode");
                ObjectReference size = mode.newInstance(thread, mode.concreteMethodByName("<init>", "(II)V"),
                        Arrays.asList(vm.mirrorOf(Integer.parseInt(args[2])), vm.mirrorOf(Integer.parseInt(args[3]))),
                        ObjectReference.INVOKE_SINGLE_THREADED);
                callStatic(display, "setDisplayMode", size);
                call(minecraft, "func_71370_a/resize", vm.mirrorOf(Integer.parseInt(args[2])), vm.mirrorOf(Integer.parseInt(args[3])));
                return;
            case "clientNav":
                ObjectReference hud = object(field(proxy, "hud"));
                System.out.println("compass=" + field(hud, "outside") + " primary=" + (field(hud, "primary") != null));
                return;
            case "clientGraph":
                ObjectReference graph = object(field(minecraft, "field_71462_r/currentScreen"));
                ObjectReference graphEntries = object(field(graph, "graphEntries"));
                int locked = 0;
                int count = integer(call(graphEntries, "size"));
                for (int i = 0; i < count; i++) {
                    ObjectReference node = object(call(graphEntries, "get", vm.mirrorOf(i)));
                    if (field(node, "state") == null) locked++;
                }
                System.out.println("layout=" + string(field(graph, "layout")) + " nodes=" + count + " locked=" + locked);
                return;

            case "clientGraphSelectFirst":
                ObjectReference board = object(field(minecraft, "field_71462_r/currentScreen"));
                ObjectReference viewport = object(field(board, "graphArea"));
                call(board, "func_73864_a/mouseClicked", vm.mirrorOf(integer(field(viewport, "x")) + 23),
                        vm.mirrorOf(integer(field(viewport, "y")) + 26), vm.mirrorOf(0));
                return;
