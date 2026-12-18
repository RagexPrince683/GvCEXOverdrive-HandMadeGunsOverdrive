package hmggvcmob.military;

import net.minecraft.entity.player.EntityPlayerMP;

import java.util.UUID;

/** Personal service and political submission use the same settlement transaction as dissolution. */
final class FactionSubmission {
    private FactionSubmission() {}

    static Preview preview(UUID actor, String target) {
        FactionDissolution.Change change = validate(actor, target);
        FactionDissolution.Preview affected = FactionDissolution.preview(change);
        return new Preview(affected, change.mode == FactionDissolution.Mode.SUBMIT,
                MilitaryRelations.displayName(change.successor));
    }

    static String restriction(UUID actor, String target) {
        try {
            validate(actor, target);
            return "";
        } catch (IllegalArgumentException invalid) {
            return invalid.getMessage();
        }
    }

    static String pledge(EntityPlayerMP player, String target) {
        try {
            FactionDissolution.Change change = validate(player.getUniqueID(), target);
            if (MilitaryRelations.dynamic(target)) return FactionOffice.apply(player, target);
            String result = FactionDissolution.commit(change);
            if (target.equals(MilitaryRelations.serviceFaction(player.getUniqueID()))) CampaignProgress.allegiance(player, target, false);
            return result;
        } catch (IllegalArgumentException invalid) {
            return invalid.getMessage();
        }
    }

    static String approve(UUID actor, String target) {
        MilitaryEconomy.Account account = MilitaryEconomy.get().findAccount(actor);
        if (account == null || !target.equals(account.pledgeRequest) || !account.pledgeConsent
                || !MilitaryRelations.sovereign(target).equals(account.pledgeSovereign)) return "faction_pledge_consent";
        try {
            String result = FactionDissolution.commit(validate(actor, target));
            if (target.equals(MilitaryRelations.serviceFaction(actor))) CampaignProgress.allegiance(FactionOffice.online(actor), target, false);
            return result;
        } catch (IllegalArgumentException invalid) {
            return invalid.getMessage();
        }
    }

    private static FactionDissolution.Change validate(UUID actor, String target) {
        if (FactionDissolution.pending()) throw new IllegalArgumentException("faction_delete_storage");
        String internal = MilitaryRelations.allegiance(actor);
        String founded = FactionOffice.founded(actor);
        String leader = MilitaryRelations.sovereign(founded);
        if (target.equals(internal) || !leader.isEmpty() && target.equals(leader)) throw new IllegalArgumentException("pledge_already");
        if (!internal.isEmpty() && !internal.equals(founded) || !leader.equals(founded)) throw new IllegalArgumentException("faction_leave_first");
        if (MilitaryRelations.dynamic(target)) {
            if (!MilitaryRelations.available(target)) throw new IllegalArgumentException("pledge_closed");
            if (!founded.isEmpty() && !MilitaryRelations.sovereign(target).equals(target)) throw new IllegalArgumentException("faction_suzerain");
            if (MilitaryRelations.hostileToPlayer(actor, target)) throw new IllegalArgumentException("pledge_hostile");
        } else {
            String restriction = MilitaryRelations.pledgeRestriction(actor, target);
            if (!restriction.isEmpty()) throw new IllegalArgumentException(restriction);
        }
        boolean submission = !founded.isEmpty();
        return new FactionDissolution.Change(submission ? FactionDissolution.Mode.SUBMIT : FactionDissolution.Mode.COMMISSION,
                submission ? founded : target, MilitaryRelations.sovereign(target), null, actor);
    }

    static String renounce(EntityPlayerMP player) {
        return renounce(player.getUniqueID());
    }

    static String renounce(UUID id) {
        if (!FactionOffice.founded(id).isEmpty()) return "faction_founder";
        String former = MilitaryRelations.serviceFaction(id);
        if (former.isEmpty()) {
            MilitaryEconomy economy = MilitaryEconomy.get();
            MilitaryEconomy.Account account = economy.findAccount(id);
            if (account != null && !account.pledgeRequest.isEmpty()) {
                account.pledgeRequest = "";
                account.pledgeConsent = false;
                account.pledgeSovereign = "";
                economy.changed(account);
                return "renounced";
            }
            return "faction_invalid";
        }
        return FactionDissolution.commit(new FactionDissolution.Change(FactionDissolution.Mode.RENOUNCE, "", former, null, id));
    }

    static String independence(UUID actor) {
        String faction = FactionOffice.founded(actor);
        String former = MilitaryRelations.sovereign(faction);
        if (faction.isEmpty() || former.equals(faction)) return "faction_authority";
        return FactionDissolution.commit(new FactionDissolution.Change(FactionDissolution.Mode.RELEASE, faction, former, null, actor));
    }

    static void commission(MilitaryEconomy economy, UUID player, String faction) {
        MilitaryEconomy.Account account = economy.account(player);
        if (faction.equals(account.allegiance)) return;
        account.allegiance = faction;
        clearApplication(account);
        account.factionNotice = MilitaryRelations.dynamic(faction) ? "faction_accepted" : "faction_pledged_notice";
        account.allegianceAfter = MilitaryEconomy.now() + MilitaryConfig.allegianceCooldown;
        economy.changed(account);
    }

    static void integrate(MilitaryEconomy economy, String faction, String sovereign, UUID actor) {
        MilitaryRelations.Faction profile = MilitaryRelations.definition(faction);
        if (profile == null || sovereign.equals(profile.suzerain)) return;
        if (!MilitaryRelations.setSuzerain(faction, sovereign)) throw new IllegalStateException("Invalid validated suzerain " + sovereign);
        MilitaryRelations.discardSovereignDiplomacy(faction);
        FactionDissolution.removeOverrides(economy, faction::equals);
        for (MilitaryEconomy.Account account : economy.accounts()) {
            if (actor.equals(account.owner)) clearApplication(account);
            if (MilitaryRelations.member(account, faction)) {
                account.allianceNotices.clear();
                account.factionNotice = "faction_submitted_notice";
                economy.changed(account);
            }
        }
        economy.markDirty();
    }

    static void resign(MilitaryEconomy economy, UUID player, String former) {
        MilitaryEconomy.Account account = economy.account(player);
        if (account.allegiance.isEmpty()) return;
        account.allegiance = "";
        account.allianceNotices.clear();
        clearApplication(account);
        account.allegianceAfter = MilitaryEconomy.now() + MilitaryConfig.allegianceCooldown;
        MilitaryRelations.renunciationPenalty(account, former);
        economy.changed(account);
    }

    static void release(MilitaryEconomy economy, String faction, String former, UUID founder) {
        MilitaryRelations.Faction profile = MilitaryRelations.definition(faction);
        if (profile == null || profile.suzerain.isEmpty()) return;
        release(economy, faction, profile);
        MilitaryEconomy.Account account = economy.account(founder);
        account.allegianceAfter = MilitaryEconomy.now() + MilitaryConfig.allegianceCooldown;
        // Ending service is an explicit political decision. This pairing cannot immediately auto-ally again.
        if (!MilitaryRelations.dynamic(former)) profile.automaticAlliances.add(former);
        MilitaryRelations.renunciationPenalty(account, former);
        economy.changed(account);
    }

    static void releaseDependents(MilitaryEconomy economy, String faction) {
        for (String dependent : MilitaryRelations.factions()) {
            if (!MilitaryRelations.dynamic(dependent)) continue;
            MilitaryRelations.Faction profile = MilitaryRelations.definition(dependent);
            if (faction.equals(profile.suzerain)) release(economy, dependent, profile);
        }
    }

    private static void release(MilitaryEconomy economy, String faction, MilitaryRelations.Faction profile) {
        MilitaryRelations.setSuzerain(faction, "");
        MilitaryRelations.discardSovereignDiplomacy(faction);
        for (MilitaryEconomy.Account member : economy.accounts()) {
            if (MilitaryRelations.member(member, profile.id)) {
                member.factionNotice = "faction_independent_notice";
                economy.changed(member);
            }
        }
        economy.markDirty();
    }

    private static void clearApplication(MilitaryEconomy.Account account) {
        account.pledgeRequest = "";
        account.pledgeConsent = false;
        account.pledgeSovereign = "";
    }

    static final class Preview {
        final int members, settlements, groups, personnel, conflicts;
        final boolean submission;
        final String destination;

        Preview(FactionDissolution.Preview affected, boolean submission, String destination) {
            members = affected.members;
            settlements = affected.settlements;
            groups = affected.groups;
            personnel = affected.personnel;
            conflicts = affected.conflicts;
            this.submission = submission;
            this.destination = destination;
        }
    }
}
