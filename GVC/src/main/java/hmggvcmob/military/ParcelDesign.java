package hmggvcmob.military;

interface ParcelDesign {
    int height();
    int housing();
    void build(DistrictPlan.Box clip, boolean objective);
}
