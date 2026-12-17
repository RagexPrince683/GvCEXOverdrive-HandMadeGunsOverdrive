import com.sun.jdi.ArrayReference;
import com.sun.jdi.Bootstrap;
import com.sun.jdi.Field;
import com.sun.jdi.Method;
import com.sun.jdi.ObjectReference;
import com.sun.jdi.PrimitiveValue;
import com.sun.jdi.ReferenceType;
import com.sun.jdi.ThreadReference;
import com.sun.jdi.Value;
import com.sun.jdi.VirtualMachine;
import com.sun.jdi.connect.AttachingConnector;
import com.sun.jdi.connect.Connector;
import com.sun.jdi.event.BreakpointEvent;
import com.sun.jdi.event.Event;
import com.sun.jdi.event.EventSet;
import com.sun.jdi.request.BreakpointRequest;
import com.sun.jdi.request.EventRequest;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Read-only measurements from the production server at tick boundaries. */
public final class MilitaryProbe {
    private static final String SERVER = "net.minecraft.server.MinecraftServer";

    private final VirtualMachine vm;

    private MilitaryProbe(VirtualMachine vm) {
        this.vm = vm;
    }

    public static void main(String[] args) throws Exception {
        if (args.length < 2) {
            throw new IllegalArgumentException("Usage: MilitaryProbe <JDWP port> timing | "
                    + "MilitaryProbe <JDWP port> sample <dimension> <x> <z> <radius> <samples> <tick interval> | "
                    + "MilitaryProbe <JDWP port> route <dimension> <entity ID>");
        }
        AttachingConnector connector = Bootstrap.virtualMachineManager().attachingConnectors().stream()
                .filter(candidate -> "dt_socket".equals(candidate.transport().name())).findFirst().get();
        Map<String, Connector.Argument> options = connector.defaultArguments();
        options.get("hostname").setValue("127.0.0.1");
        options.get("port").setValue(args[0]);
        VirtualMachine vm = connector.attach(options);
        try {
            MilitaryProbe probe = new MilitaryProbe(vm);
            if ("timing".equals(args[1]) && args.length == 2) probe.timing();
            else if ("route".equals(args[1]) && args.length == 4) {
                probe.route(Integer.parseInt(args[2]), Integer.parseInt(args[3]));
            }
            else if ("sample".equals(args[1]) && args.length == 8) {
                probe.sample(Integer.parseInt(args[2]), Double.parseDouble(args[3]), Double.parseDouble(args[4]),
                        Double.parseDouble(args[5]), Integer.parseInt(args[6]), Integer.parseInt(args[7]));
            } else throw new IllegalArgumentException("Unknown probe or argument count: " + args[1]);
        } finally {
            vm.dispose();
        }
    }

    private void timing() throws Exception {
        long[] nanos = atTick(1, (server, thread) -> {
            ArrayReference recorded = (ArrayReference)field(server, "tickTimeArray", "field_71311_j");
            return recorded.getValues().stream().mapToLong(value -> ((PrimitiveValue)value).longValue())
                    .filter(value -> value > 0).sorted().toArray();
        });
        if (nanos.length == 0) throw new IllegalStateException("Wait for the server to finish startup");
        System.out.printf(Locale.ROOT, "ticks,median_ms,p95_ms,max_ms%n%d,%.3f,%.3f,%.3f%n", nanos.length,
                nanos[(nanos.length - 1) / 2] / 1e6, nanos[(int)Math.ceil(nanos.length * .95) - 1] / 1e6,
                nanos[nanos.length - 1] / 1e6);
    }

    private void sample(int dimension, double centerX, double centerZ, double radius, int count, int interval)
            throws Exception {
        if (count < 1 || count > 120 || interval < 1 || interval > 200 || !(radius > 0 && radius <= 512)) {
            throw new IllegalArgumentException("Use 1–120 samples, 1–200 ticks between samples and a radius of at most 512");
        }
        System.out.println("tick,entity,type,x,y,z,body_yaw,head_yaw,look_pitch,horizontal_motion,vertical_motion,target");
        for (int index = 0; index < count; index++) {
            List<String> rows = atTick(index == 0 ? 1 : interval, (server, thread) -> {
                ObjectReference world = world(server, thread, dimension);
                int tick = ((PrimitiveValue)field(server, "tickCounter", "field_71315_w")).intValue();
                ObjectReference loaded = (ObjectReference)field(world, "loadedEntityList", "field_72996_f");
                ArrayReference entities = (ArrayReference)invoke(loaded, thread, "toArray", "toArray", "()[Ljava/lang/Object;");
                List<String> result = new ArrayList<>();
                Map<String, List<Field>> layouts = new HashMap<>();
                for (Value value : entities.getValues()) {
                    ObjectReference entity = (ObjectReference)value;
                    if (entity == null) continue;
                    ReferenceType type = entity.referenceType();
                    if (!tracked(type.name())) continue;
                    List<Field> fields = layouts.computeIfAbsent(type.name(), ignored -> layout(type));
                    Map<Field, Value> values = entity.getValues(fields);
                    double x = number(values.get(fields.get(1))), z = number(values.get(fields.get(3)));
                    if (Math.hypot(x - centerX, z - centerZ) > radius) continue;
                    boolean living = fields.size() == 12;
                    String body = values.get(fields.get(living ? 9 : 7)).toString();
                    String head = living ? values.get(fields.get(10)).toString() : "";
                    Value target = living ? values.get(fields.get(11)) : null;
                    String targetId = target == null ? "" : field((ObjectReference)target, "entityId", "field_145783_c").toString();
                    result.add(String.format(Locale.ROOT, "%d,%s,%s,%.4f,%s,%.4f,%s,%s,%s,%.5f,%s,%s",
                            tick, values.get(fields.get(0)), type.name(), x, values.get(fields.get(2)), z, body, head,
                            values.get(fields.get(8)), Math.hypot(number(values.get(fields.get(4))),
                            number(values.get(fields.get(6)))), values.get(fields.get(5)), targetId));
                }
                return result;
            });
            for (String row : rows) System.out.println(row);
        }
    }

    private void route(int dimension, int entityId) throws Exception {
        Value diagnostics = atTick(1, (server, thread) -> {
            ObjectReference entity = (ObjectReference)invoke(world(server, thread, dimension), thread,
                    "getEntityByID", "func_73045_a", "(I)Lnet/minecraft/entity/Entity;", vm.mirrorOf(entityId));
            if (entity == null) throw new IllegalArgumentException("Entity is absent from the loaded dimension: " + entityId);
            ObjectReference navigator = (ObjectReference)invoke(entity, thread, "getNavigator", "func_70661_as",
                    "()Lnet/minecraft/pathfinding/PathNavigate;");
            return invoke(navigator, thread, "diagnostics", "diagnostics", "()Ljava/lang/String;");
        });
        System.out.println(((com.sun.jdi.StringReference)diagnostics).value());
    }

    private ObjectReference world(ObjectReference server, ThreadReference thread, int dimension) throws Exception {
        return (ObjectReference)invoke(server, thread, "worldServerForDimension", "func_71218_a",
                "(I)Lnet/minecraft/world/WorldServer;", vm.mirrorOf(dimension));
    }

    private static List<Field> layout(ReferenceType type) {
        List<Field> fields = new ArrayList<>(Arrays.asList(
                find(type, "entityId", "field_145783_c"), find(type, "posX", "field_70165_t"),
                find(type, "posY", "field_70163_u"), find(type, "posZ", "field_70161_v"),
                find(type, "motionX", "field_70159_w"), find(type, "motionY", "field_70181_x"),
                find(type, "motionZ", "field_70179_y"), find(type, "rotationYaw", "field_70177_z"),
                find(type, "rotationPitch", "field_70125_A")));
        Field head = type.fieldByName("rotationYawHead");
        if (head == null) head = type.fieldByName("field_70759_as");
        if (head != null) {
            fields.add(find(type, "renderYawOffset", "field_70761_aq"));
            fields.add(head);
            fields.add(find(type, "attackTarget", "field_70696_bz"));
        }
        return fields;
    }

    private static boolean tracked(String name) {
        return name.equals("hmggvcmob.military.EntityMilitaryUnit") || name.equals("hmggvcmob.military.EntityCivilian")
                || name.equals("hmggvcmob.military.EntityMilitaryTrader") || name.startsWith("hmggvcmob.entity.friend.GVCEntity")
                && !name.endsWith("Flag") || name.startsWith("hmggvcmob.entity.guerrilla.GVCEntity")
                || name.startsWith("mcheli.tank.MCH_Entity") || name.startsWith("mcheli.vehicle.MCH_EntityVehicle")
                || name.equals("handmadevehicle.entity.EntityVehicle");
    }

    private static double number(Value value) {
        return ((PrimitiveValue)value).doubleValue();
    }

    private static Field find(ReferenceType type, String named, String srg) {
        Field field = type.fieldByName(named);
        if (field == null) field = type.fieldByName(srg);
        if (field == null) throw new IllegalStateException("Missing " + named + " in " + type.name());
        return field;
    }

    private static Value field(ObjectReference entity, String named, String srg) {
        return entity.getValue(find(entity.referenceType(), named, srg));
    }

    private static Method method(ReferenceType type, String named, String srg, String descriptor) {
        for (Method method : type.allMethods()) {
            if ((method.name().equals(named) || method.name().equals(srg)) && method.signature().equals(descriptor)) return method;
        }
        throw new IllegalStateException("Missing " + named + descriptor + " in " + type.name());
    }

    private static Value invoke(ObjectReference object, ThreadReference thread, String named, String srg,
                                String descriptor, Value... args) throws Exception {
        return object.invokeMethod(thread, method(object.referenceType(), named, srg, descriptor), Arrays.asList(args),
                ObjectReference.INVOKE_SINGLE_THREADED);
    }

    private <T> T atTick(int interval, Inspection<T> inspection) throws Exception {
        ReferenceType server = vm.classesByName(SERVER).get(0);
        BreakpointRequest breakpoint = vm.eventRequestManager().createBreakpointRequest(
                method(server, "tick", "func_71217_p", "()V").location());
        breakpoint.setSuspendPolicy(EventRequest.SUSPEND_EVENT_THREAD);
        breakpoint.addCountFilter(interval);
        breakpoint.enable();
        try {
            long limit = System.currentTimeMillis() + 25_000 + 100L * interval;
            while (System.currentTimeMillis() < limit) {
                EventSet events = vm.eventQueue().remove(1_000);
                if (events == null) continue;
                try {
                    for (Event event : events) {
                        if (event.request() != breakpoint) continue;
                        ThreadReference thread = ((BreakpointEvent)event).thread();
                        return inspection.inspect(thread.frame(0).thisObject(), thread);
                    }
                } finally {
                    events.resume();
                }
            }
            throw new IllegalStateException("Server did not reach the tick breakpoint");
        } finally {
            vm.eventRequestManager().deleteEventRequest(breakpoint);
        }
    }

    private interface Inspection<T> {
        T inspect(ObjectReference server, ThreadReference thread) throws Exception;
    }
}
