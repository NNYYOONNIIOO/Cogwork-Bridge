package com.cogwork.cogworkbridge.content.trains.track;

import com.cogwork.cogworkbridge.util.StringChecks;
import com.google.common.collect.ImmutableList;
import net.minecraft.block.Block;
import com.cogwork.cogworkbridge.content.contraptions.bearing.BearingContraption;
import com.cogwork.cogworkbridge.content.logistics.port.MailboxNetwork;
import com.cogwork.cogworkbridge.content.logistics.transport.ContraptionItemStorage;
import net.minecraft.block.state.IBlockState;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import com.cogwork.cogworkbridge.content.contraptions.bearing.BearingContraptionEntity;
import com.cogwork.cogworkbridge.content.contraptions.bearing.ContraptionInteractionMath;
import com.cogwork.cogworkbridge.content.decoration.SeatEntity;
import com.cogwork.cogworkbridge.network.ModNetwork;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityMinecartEmpty;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.datasync.DataParameter;
import net.minecraft.network.datasync.DataSerializers;
import net.minecraft.network.datasync.EntityDataManager;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import javax.annotation.Nullable;
import java.util.UUID;
import java.util.ArrayList;
import java.util.List;

/** Server-authoritative track position carrying one moving-world carriage. */
public final class RailwayCarriageEntity extends EntityMinecartEmpty {
    enum DriveStart { STARTED, OCCUPIED, UNAVAILABLE }

    public static final double MAX_STRAIGHT_SPEED = 1.05D;
    private static final int DRIVER_TIMEOUT = 20;
    private static final DataParameter<NBTTagCompound> DATA_COUPLING =
            EntityDataManager.createKey(RailwayCarriageEntity.class, DataSerializers.COMPOUND_TAG);
    private static final DataParameter<Float> DATA_DRIVING_SPEED =
            EntityDataManager.createKey(RailwayCarriageEntity.class, DataSerializers.FLOAT);
    @Nullable private TrainCoupling coupling;
    private boolean couplingsInitialized;
    @Nullable private TrackCursor cursor,previousCursor;
    @Nullable private TrackCursor secondBogeyCursor;
    @Nullable private TrackCursor previousSecondBogeyCursor;
    @Nullable private Vec3d expectedPosition;
    private long collisionMotionTick = Long.MIN_VALUE;
    @Nullable private UUID bodyId,driver;
    private double speed;
    private int controls;
    private int driverDirection=1;
    @Nullable private BlockPos driverControls;
    private boolean driverWasSeated;
    private long lastInput;
    private long lastHonk = Long.MIN_VALUE / 2;
    private boolean crashed;
    private int damageGraceTicks = 10;
    private int crashDirection = 1;
    @Nullable private TrainSchedule schedule;
    private int scheduleIndex,waitTicks;
    private boolean scheduleWaiting,schedulePaused,scheduleFinished;
    @Nullable private List<RailwayNetworkData.Travel> route;
    @Nullable private List<RailwayNetworkData.Travel> previousRoute;
    @Nullable private RailwayNetworkData.Node destination;
    @Nullable private net.minecraft.util.math.BlockPos destinationStation;
    private int automaticDirection;
    private long nextRouteAttempt;
    private int destinationDimension;
    private boolean manualDocking;
    @Nullable private TrainStationNavigation.Approach nearbyStation;
    private long nextManualStationSearch;
    @Nullable private BlockPos dockedStation;
    private int dockedDimension;
    private boolean portalPending;
    @Nullable RailwayPortals.Passage portalPassage;
    private boolean portalProxy;
    @Nullable private UUID portalBodyId;
    public boolean awaitingPortalTransfer(){return portalPending;}
    public boolean isPortalProxy(){return portalProxy;}
    @Nullable public RailwayCarriageEntity portalOwner() {
        if(!portalProxy)return this;
        Entity owner=findTrainEntity(getUniqueID());return owner instanceof RailwayCarriageEntity?((RailwayCarriageEntity) owner):null;
    }
    @Nullable RailwayCarriageEntity portalCopy() {
        if(portalProxy)return portalOwner();
        if(portalPassage==null||world.getMinecraftServer()==null)return null;
        WorldServer other=world.getMinecraftServer().getWorld(portalPassage.targetDimension());
        Entity entity=other==null?null:other.getEntityFromUuid(getUniqueID());
        return entity instanceof RailwayCarriageEntity&&((RailwayCarriageEntity) entity).portalProxy&&!((RailwayCarriageEntity) entity).isDead?((RailwayCarriageEntity) entity):null;
    }
    void initializePortalCopy(RailwayCarriageEntity owner,BearingContraptionEntity copy) {
        portalProxy=true;portalPassage=owner.portalPassage;bodyId=copy.getUniqueID();portalBodyId=null;
        TrainDimensionTransfer.updateRegistration(this);
        clearDriving();trainPath=null;route=null;copyPortalPosition(owner);
    }
    void copyPortalPosition(RailwayCarriageEntity owner) {
        Vec3d at=owner.portalPassage.map(owner.getPositionVector());
        prevPosX=posX;prevPosY=posY;prevPosZ=posZ;
        motionX=at.x-posX;motionY=at.y-posY;motionZ=at.z-posZ;
        setPosition(at.x,at.y,at.z);speed=owner.speed;cursor=owner.cursor;secondBogeyCursor=owner.secondBogeyCursor;
        velocityChanged=true;
    }
    void rememberPortalBody(BearingContraptionEntity copy){portalBodyId=copy.getUniqueID();}
    @Nullable BearingContraptionEntity savedPortalBody(WorldServer level) {
        Entity entity=portalBodyId==null?null:level.getEntityFromUuid(portalBodyId);
        return entity instanceof BearingContraptionEntity&&!((BearingContraptionEntity) entity).isDead?((BearingContraptionEntity) entity):null;
    }
    void clearPortal(){portalPassage=null;portalBodyId=null;portalProxy=false;portalPending=false;TrainDimensionTransfer.updateRegistration(this);}
    void markPortalReplacement(){portalPending=true;}
    boolean bogeysInDimension(int dimension) {
        RailwayNetworkData graph=RailwayNetworkData.get(world);
        return cursor!=null&&cursor.dimension(graph)==dimension
                &&(secondBogeyCursor==null||secondBogeyCursor.dimension(graph)==dimension);
    }
    @Nullable private Vec3d physicalPosition(TrackCursor position,Vec3d at) {
        RailwayNetworkData graph=RailwayNetworkData.get(world);int dimension=position.dimension(graph);
        if(portalPassage==null) {
            BearingContraptionEntity structure=body();Vec3d direction=previousCursor==null?position.heading(graph):previousCursor.heading(graph);
            double reach=3;
            if(structure!=null&&structure.getContraption()!=null)
                for(BearingContraptionEntity part:structure.railwayPortalParts())for(BearingContraption.Snapshot snapshot:part.getContraption().blocks().values()) {
                    Vec3d point=part.localBlockCenterToWorld(part.localPos(snapshot)).subtract(getPositionVector());
                    reach=Math.max(reach,Math.hypot(point.x,point.z)+3);
                }
            RailwayPortals.Passage candidate=RailwayPortals.nearby(world,getPositionVector(),direction,reach);
            if(candidate!=null&&structure!=null&&structure.getContraption()!=null) {
                double max=-Double.MAX_VALUE;
                for(BearingContraptionEntity part:structure.railwayPortalParts())for(BearingContraption.Snapshot snapshot:part.getContraption().blocks().values())
                    max=Math.max(max,candidate.sourceDistance(part.localBlockCenterToWorld(part.localPos(snapshot))));
                if(dimension!=world.provider.getDimension()||max>=-1.5) {
                    portalPassage=candidate;
                    TrainDimensionTransfer.updateRegistration(this);
                }
            }
        }
        if(dimension==world.provider.getDimension())return at;
        if(portalPassage!=null&&dimension==portalPassage.targetDimension())return portalPassage.reverse().map(at);
        return null;
    }
    private final ScheduleWaitRuntime waitRuntime=new ScheduleWaitRuntime();
    private double throttle=1D;
    private String runTitle="";
    private int ticksInTransit;
    private double routeStartedDistance;
    private int[] transitTimes=new int[TrainSchedule.MAX_ENTRIES];
    { java.util.Arrays.fill(transitTimes,-1); }
    public net.minecraft.util.math.BlockPos stationPosition() { return destinationStation; }
    @Nullable public World stationWorld() {
        MinecraftServer server=world.getMinecraftServer();
        if(server==null)return world;
        for(WorldServer level:server.worlds)if(level.provider.getDimension()==destinationDimension)return level;
        return null;
    }
    public String runTitle() { return runTitle; }
    public String trainName() { return hasCustomName()?getCustomNameTag():"Train "+trainId().toString().substring(0,8); }
    public boolean schedulePaused() { return schedulePaused; }
    public boolean hasSchedule() { return schedule!=null; }
    public String waitingStatus() { return schedule==null||schedulePaused||!scheduleWaiting||scheduleComplete()||!schedule.cyclic&&scheduleIndex==schedule.entries.size()-1?"":waitRuntime.status(schedule.entries.get(scheduleIndex)); }
    public boolean scheduleComplete() { return schedule!=null&&scheduleFinished; }
    public boolean resumeSchedule() {
        if(crashed||schedule==null||!schedulePaused||scheduleComplete())return false;
        schedulePaused=false;route=null;nextRouteAttempt=0;return true;
    }
    public boolean validConductorSeat(com.cogwork.cogworkbridge.content.decoration.SeatEntity seat) {
        return conductorDirection(seat,1)||conductorDirection(seat,-1);
    }
    private boolean conductorDirection(com.cogwork.cogworkbridge.content.decoration.SeatEntity seat,int sign) {
        BearingContraptionEntity structure=body();if(structure==null||!seat.belongsTo(structure)||structure.getContraptionLocalWorld()==null)return false;
        Vec3d heading=heading();if(heading==null)return false;
        for(EnumFacing side:net.minecraft.util.EnumFacing.HORIZONTALS) {
            IBlockState state=structure.getContraptionLocalWorld().getBlockState(seat.localPosition().offset(side));
            if(state.getBlock() instanceof TrainControlsBlock&&state.getValue(TrainControlsBlock.FACING)==side.getOpposite()
                    &&structure.localFacingVectorToWorld(side).dotProduct(heading)*sign>.5)return true;
        }return false;
    }
    public boolean hasConductor(int sign) {
        List<RailwayCarriageEntity> cars=trainCarriages();if(cars==null)return false;
        for(RailwayCarriageEntity original:cars)for(RailwayCarriageEntity car:original.dimensionalCopies()) {
            BearingContraptionEntity body=car.body();if(body==null||body.getContraptionLocalWorld()==null)continue;
            for(Entity entity:car.world.loadedEntityList)
                if(entity instanceof com.cogwork.cogworkbridge.content.decoration.SeatEntity
                        &&((com.cogwork.cogworkbridge.content.decoration.SeatEntity) entity).getPassengers().stream().anyMatch(p->p instanceof net.minecraft.entity.EntityLivingBase)
                        &&car.conductorDirection(((com.cogwork.cogworkbridge.content.decoration.SeatEntity) entity),sign))return true;
            if(body.getContraption()!=null)for(BearingContraption.Snapshot snapshot:body.getContraption().blocks().values()) {
                BlockPos local=body.localPos(snapshot);IBlockState state=body.getContraptionLocalWorld().getBlockState(local);
                Block burnerCandidate = state.getBlock();
                if(!(burnerCandidate instanceof com.cogwork.cogworkbridge.content.processing.burner.BlazeBurnerBlock)||!((com.cogwork.cogworkbridge.content.processing.burner.BlazeBurnerBlock) burnerCandidate).isOccupied())continue;
                for(EnumFacing side:net.minecraft.util.EnumFacing.HORIZONTALS) {
                    IBlockState controls=body.getContraptionLocalWorld().getBlockState(local.offset(side));
                    if(controls.getBlock() instanceof TrainControlsBlock&&controls.getValue(TrainControlsBlock.FACING)==side.getOpposite()
                            &&car.heading()!=null&&body.localFacingVectorToWorld(side).dotProduct(car.heading())*sign>.5)return true;
                }
            }
        }return false;
    }
    @Nullable private UUID trainLeader, driverCarriage;
    private final List<UUID> trainMembers = new ArrayList<>();
    private double trainOffset, secondBogeyOffset = -1D;
    @Nullable private TrainPath trainPath, previousTrainPath;

    public RailwayCarriageEntity(World world) {
        super(world);setSize(.05F,.05F);noClip=true;canBePushed=false;setInvisible(true);setNoGravity(true);
    }
    @Override protected void entityInit() {
        super.entityInit();
        dataManager.register(DATA_COUPLING, new NBTTagCompound());
        dataManager.register(DATA_DRIVING_SPEED, 0F);
    }
    @Override public void notifyDataManagerChange(DataParameter<?> key) {
        super.notifyDataManagerChange(key);
        if (DATA_COUPLING.equals(key)) coupling = TrainCoupling.read(dataManager.get(DATA_COUPLING));
    }
    @Nullable public TrainCoupling coupling() { return coupling; }

    public void initialize(TrackCursor cursor) {
        this.cursor=cursor;
        Vec3d position=cursor.position(RailwayNetworkData.get(world));
        if(position!=null)setPosition(position.x,position.y,position.z);
        prevPosX=posX;prevPosY=posY;prevPosZ=posZ;
    }
    public void attach(BearingContraptionEntity body){bodyId=body.getUniqueID();}
    /** A removed body cannot leave behind an invisible railway controller. Missing/unloaded bodies are not removed here. */
    public void discardWithBody(BearingContraptionEntity body) {
        if (!world.isRemote && !portalPending && body.getUniqueID().equals(bodyId)) setDead();
    }
    public UUID trainId(){return trainLeader == null ? getUniqueID() : trainLeader;}
    @Nullable public RailwayCarriageEntity trainController() {
        if(portalProxy){RailwayCarriageEntity owner=portalOwner();return owner==null?null:owner.trainController();}
        if (trainLeader == null || trainLeader.equals(getUniqueID())) return this;
        Entity entity = findTrainEntity(trainLeader);
        return entity instanceof RailwayCarriageEntity && !((RailwayCarriageEntity) entity).isDead ? ((RailwayCarriageEntity) entity) : null;
    }
    @Nullable public List<RailwayCarriageEntity> trainCarriages() {
        RailwayCarriageEntity leader = trainController();
        if (leader == null) return null;
        if (leader.trainLeader == null) return ImmutableList.of(leader);
        if (!(world instanceof WorldServer) || leader.trainMembers.isEmpty()) return null;
        List<RailwayCarriageEntity> result = new ArrayList<>();
        for (UUID id : leader.trainMembers) {
            Entity entity = findTrainEntity(id);
            if (!(entity instanceof RailwayCarriageEntity) || ((RailwayCarriageEntity) entity).isDead
                    || !leader.getUniqueID().equals(((RailwayCarriageEntity) entity).trainLeader) || ((RailwayCarriageEntity) entity).body() == null) return null;
            RailwayCarriageEntity carriage = (RailwayCarriageEntity) entity;
            result.add(carriage);
        }
        return result;
    }
    public List<RailwayCarriageEntity> dimensionalCopies() {
        RailwayCarriageEntity copy=portalCopy();return copy==null?ImmutableList.of(this):ImmutableList.of(this,copy);
    }
    static void configureTrain(List<RailwayCarriageEntity> carriages, TrainPath path,
                               List<Double> offsets, List<Double> secondOffsets) {
        RailwayCarriageEntity leader = carriages.get(0);
        UUID id = leader.getUniqueID();
        leader.trainPath = path;
        for (int i = 0; i < carriages.size(); i++) {
            RailwayCarriageEntity carriage = carriages.get(i);
            carriage.trainLeader = id;
            carriage.trainOffset = offsets.get(i);
            carriage.secondBogeyOffset = secondOffsets.get(i);
            leader.trainMembers.add(carriage.getUniqueID());
        }
        leader.placeTrain(RailwayNetworkData.get(leader.world), carriages, false);
        leader.initializeCouplings(carriages);
    }

    private void initializeCouplings(@Nullable List<RailwayCarriageEntity> carriages) {
        if (couplingsInitialized || carriages == null) return;
        for (int i = 0; i + 1 < carriages.size(); i++) {
            RailwayCarriageEntity carriage = carriages.get(i), next = carriages.get(i + 1);
            if (carriage.coupling != null && carriage.coupling.nextCarriage.equals(next.getUniqueID())) continue;
            BearingContraptionEntity firstBody = carriage.body(), nextBody = next.body();
            if (firstBody == null || nextBody == null) return;
            int bogeySpacing = carriage.secondBogeyOffset < 0D ? 0
                    : (int) Math.round(carriage.secondBogeyOffset - carriage.trainOffset);
            TrainCoupling link = TrainCoupling.between(next.getUniqueID(), firstBody.getAnchor(), bogeySpacing, nextBody.getAnchor());
            if (link == null) continue;
            carriage.dataManager.set(DATA_COUPLING, link.write());
            RailwayCarriageEntity copy = carriage.portalCopy();
            if (copy != null) copy.dataManager.set(DATA_COUPLING, link.write());
        }
        couplingsInitialized = true;
    }

    private Entity findTrainEntity(UUID id) {
        if(world.getMinecraftServer()==null)return null;
        for(WorldServer level:world.getMinecraftServer().worlds){Entity entity=level.getEntityFromUuid(id);if(entity!=null&&!entity.isDead&&! (entity instanceof RailwayCarriageEntity&&(((RailwayCarriageEntity) entity).portalPending||((RailwayCarriageEntity) entity).portalProxy)))return entity;}return null;
    }
    void transferredFrom(RailwayCarriageEntity old) {
        speed=old.speed;portalPending=false;route=old.route;destination=old.destination;automaticDirection=old.automaticDirection;nextRouteAttempt=0;
        driver=old.driver;driverCarriage=old.driverCarriage;controls=old.controls;lastInput=world.getTotalWorldTime();secondBogeyCursor=old.secondBogeyCursor;
        driverDirection=old.driverDirection;driverControls=old.driverControls;driverWasSeated=old.driverWasSeated;
        manualDocking=old.manualDocking;nearbyStation=old.nearbyStation;
        dockedStation=old.dockedStation;dockedDimension=old.dockedDimension;
        destinationStation=old.destinationStation;destinationDimension=old.destinationDimension;
        crashed=old.crashed;crashDirection=old.crashDirection;damageGraceTicks=10;
        routeStartedDistance=old.routeStartedDistance;previousTrainPath=old.previousTrainPath;
        previousRoute=old.previousRoute;
        expectedPosition=getPositionVector();previousCursor=old.previousCursor;previousSecondBogeyCursor=old.previousSecondBogeyCursor;
    }
    void resumeDriverAfterTransfer() {
        RailwayCarriageEntity leader=trainController();if(leader==null||leader.driver==null||!getUniqueID().equals(leader.driverCarriage))return;
        EntityPlayerMP player=world.getMinecraftServer().getPlayerList().getPlayerByUUID(leader.driver);
        if(player!=null) {
            RailwayCarriageEntity controlled=player.world==world?this:portalCopy();
            if(controlled!=null&&player.world==controlled.world)com.cogwork.cogworkbridge.network.ModNetwork.CHANNEL.sendTo(new TrainControlClientPacket(controlled.getEntityId(),leader.driverControls),player);
        }
    }
    void portalFailed() {
        portalPending=false;speed=0;motionX=motionY=motionZ=0;
        if(previousCursor!=null)cursor=previousCursor;secondBogeyCursor=previousSecondBogeyCursor;
        RailwayCarriageEntity leader=trainController();
        if(leader!=null){if(leader.previousTrainPath!=null)leader.trainPath=leader.previousTrainPath;leader.previousTrainPath=null;leader.route=null;leader.destination=null;leader.nextRouteAttempt=world.getTotalWorldTime()+40;leader.haltLoadedCarriages();}
    }
    boolean hasBogeyAt(Vec3d position) {
        if(portalPassage!=null||portalProxy)return false;
        if (getPositionVector().squareDistanceTo(position) < .0625D) return true;
        Vec3d second = secondBogeyCursor == null ? null : secondBogeyCursor.position(RailwayNetworkData.get(world));
        if(secondBogeyCursor!=null&&secondBogeyCursor.dimension(RailwayNetworkData.get(world))!=world.provider.getDimension())return false;
        return second != null && second.squareDistanceTo(position) < .0625D;
    }
    private boolean placeTrain(RailwayNetworkData graph, List<RailwayCarriageEntity> carriages, boolean move) {
        if (trainPath == null) return false;
        List<TrackCursor> positions = new ArrayList<>(), secondPositions = new ArrayList<>();
        List<Vec3d> locations = new ArrayList<>();
        for (RailwayCarriageEntity carriage : carriages) {
            TrackCursor primary = trainPath.at(graph, carriage.trainOffset);
            TrackCursor secondary = carriage.secondBogeyOffset < 0D ? null : trainPath.at(graph, carriage.secondBogeyOffset);
            Vec3d location = primary == null ? null : primary.position(graph);
            if (location == null || carriage.secondBogeyOffset >= 0D && secondary == null) return false;
            World level=primary.world(world);if(level==null||!level.isBlockLoaded(new net.minecraft.util.math.BlockPos(location)))return false;
            positions.add(primary); secondPositions.add(secondary); locations.add(location);
        }
        for (int i = 0; i < carriages.size(); i++) {
            RailwayCarriageEntity carriage = carriages.get(i);
            Vec3d location = locations.get(i);
            carriage.prevPosX = carriage.posX; carriage.prevPosY = carriage.posY; carriage.prevPosZ = carriage.posZ;
            carriage.previousCursor = carriage.cursor;
            carriage.previousSecondBogeyCursor=carriage.secondBogeyCursor;
            carriage.cursor = positions.get(i); carriage.secondBogeyCursor = secondPositions.get(i);
            location=carriage.physicalPosition(carriage.cursor,location);if(location==null)return false;
            double dx = location.x - carriage.posX, dy = location.y - carriage.posY, dz = location.z - carriage.posZ;
            carriage.motionX = move ? dx : 0D; carriage.motionY = move ? dy : 0D; carriage.motionZ = move ? dz : 0D;
            carriage.collisionMotionTick = move ? carriage.world.getTotalWorldTime() : Long.MIN_VALUE;
            carriage.speed = speed;
            carriage.setPosition(location.x, location.y, location.z);
            carriage.expectedPosition = location;
            if (move && Math.abs(dx) + Math.abs(dy) + Math.abs(dz) > 1E-8D) carriage.velocityChanged = true;
        }
        return true;
    }
    private void haltLoadedCarriages() {
        speed=motionX=motionY=motionZ=0D;
        collisionMotionTick = Long.MIN_VALUE;
        UUID id=trainId();
        if(world.getMinecraftServer()!=null)for(WorldServer level:world.getMinecraftServer().worlds)
            for(RailwayCarriageEntity carriage:TrainDimensionTransfer.loaded(level))if(id.equals(carriage.trainId())) {
                carriage.speed=0D;carriage.motionX=carriage.motionY=carriage.motionZ=0D;
                carriage.collisionMotionTick=Long.MIN_VALUE;
            }
    }
    private void updateTrainOccupation(RailwayNetworkData graph,List<RailwayCarriageEntity> carriages) {
        MinecraftServer server=world.getMinecraftServer();if(server==null)return;
        for(WorldServer level:server.worlds)for(RailwayCarriageEntity car:carriages)RailwayNetworkData.get(level).updateOccupation(car);
    }
    @Nullable public BearingContraptionEntity body(){
        if(bodyId==null)return null;
        World serverCandidate;
        Entity e=(serverCandidate = world) instanceof WorldServer?((WorldServer) serverCandidate).getEntityFromUuid(bodyId):null;
        return e instanceof BearingContraptionEntity&&!((BearingContraptionEntity) e).isDead?((BearingContraptionEntity) e):null;
    }
    @Nullable public Vec3d heading(){
        if(portalProxy) {RailwayCarriageEntity owner=portalOwner();Vec3d heading=owner==null?null:owner.heading();return heading==null||portalPassage==null?null:portalPassage.mapVector(heading);}
        if (cursor == null || world.isRemote) return null;
        RailwayNetworkData graph = RailwayNetworkData.get(world);
        if (secondBogeyCursor != null) {
            Vec3d first = cursor.position(graph), second = secondBogeyCursor.position(graph);
            if(portalPassage!=null) {
                if(first!=null&&cursor.dimension(graph)==portalPassage.targetDimension())first=portalPassage.reverse().map(first);
                if(second!=null&&secondBogeyCursor.dimension(graph)==portalPassage.targetDimension())second=portalPassage.reverse().map(second);
            } else if(secondBogeyCursor.dimension(graph)!=cursor.dimension(graph))return null;
            if (first != null && second != null && first.squareDistanceTo(second) > 1E-8D)
                return second.subtract(first).normalize();
        }
        Vec3d direction=cursor.heading(graph);
        return direction!=null&&portalPassage!=null&&cursor.dimension(graph)==portalPassage.targetDimension()?portalPassage.reverse().mapVector(direction):direction;
    }
    public double speed(){return speed;}
    /** Latest server speed sample for the cab the player is driving. */
    public float drivingSpeed() { return dataManager.get(DATA_DRIVING_SPEED); }
    public boolean isCrashed() {
        RailwayCarriageEntity controller = trainController();
        return controller == null ? crashed : controller.crashed;
    }
    int damageGraceTicks() { return damageGraceTicks; }

    /** Only physical slices with a live, nonempty mounted body occupy space for train collisions. */
    boolean hasCollisionBody() {
        if (isDead || portalPending) return false;
        BearingContraptionEntity structure = body();
        if (structure == null || !structure.isMountedTo(getUniqueID())) return false;
        for (BearingContraptionEntity part : structure.railwayPortalParts()) {
            BearingContraption contraption = part.getContraption();
            if (part.isDead || contraption == null || contraption.isEmpty()) continue;
            if (!part.isRailwayInPortal()) return true;
            for (BearingContraption.Snapshot snapshot : contraption.blocks().values())
                if (part.isRailwayBlockVisible(part.localPos(snapshot))) return true;
        }
        return false;
    }

    /** A graph cursor expressed in this physical slice's coordinates, without initiating portal travel. */
    @Nullable private Vec3d collisionPosition(TrackCursor point) {
        if (point == null) return null;
        RailwayNetworkData graph = RailwayNetworkData.get(world);
        Vec3d at = point.position(graph);
        if (at == null || point.dimension(graph) == world.provider.getDimension()) return at;
        if (portalPassage == null) return null;
        return portalProxy ? portalPassage.map(at) : portalPassage.reverse().map(at);
    }
    private void addCollisionSegment(List<TrainCollision.Segment> result, Vec3d start, Vec3d end) {
        if (portalPassage != null) {
            RailwayPortals.Passage frame = portalProxy ? portalPassage.reverse() : portalPassage;
            double a = frame.sourceDistance(start), b = frame.sourceDistance(end);
            if (a > 0D && b > 0D) return;
            if (a > 0D) start = start.add(end.subtract(start).scale(a / (a - b)));
            else if (b > 0D) end = start.add(end.subtract(start).scale(a / (a - b)));
        }
        if (start.squareDistanceTo(end) > 1E-10D) result.add(new TrainCollision.Segment(world, start, end));
    }
    List<TrainCollision.Segment> collisionSegments() {
        List<TrainCollision.Segment> result = new ArrayList<>();
        if (!hasCollisionBody()) return result;
        RailwayCarriageEntity source = portalProxy ? portalOwner() : this;
        if (source == null) return result;
        Vec3d first = collisionPosition(source.cursor), second = collisionPosition(source.secondBogeyCursor), axis = heading();
        if (first == null || axis == null) return result;
        if (second == null) second = first;
        // Standard bogeys' wheel contact points are two blocks apart in upstream.
        addCollisionSegment(result, first.subtract(axis), second.add(axis));
        // Other trains may tick before this one; retain at most the preceding tick's actual sweep.
        if (source.collisionMotionTick < source.world.getTotalWorldTime() - 1L) return result;
        // Cover the leading point's travel this tick, including crossing another short train.
        Vec3d oldFirst = collisionPosition(source.previousCursor), oldSecond = collisionPosition(source.previousSecondBogeyCursor);
        if (oldFirst != null) addCollisionSegment(result, oldFirst.subtract(axis), first.subtract(axis));
        if (oldSecond != null) addCollisionSegment(result, oldSecond.add(axis), second.add(axis));
        else if (oldFirst != null) addCollisionSegment(result, oldFirst.add(axis), second.add(axis));
        return result;
    }
    List<TrainCollision.Segment> couplingSegments(RailwayCarriageEntity next) {
        List<TrainCollision.Segment> result = new ArrayList<>();
        for (RailwayCarriageEntity copy : dimensionalCopies()) for (RailwayCarriageEntity other : next.dimensionalCopies()) {
            if (copy.world != other.world || !copy.hasCollisionBody() || !other.hasCollisionBody()) continue;
            Vec3d start = copy.collisionPosition(secondBogeyCursor == null ? cursor : secondBogeyCursor);
            Vec3d end = other.collisionPosition(next.cursor);
            if (start != null && end != null) copy.addCollisionSegment(result, start, end);
        }
        return result;
    }
    void crash() {
        RailwayCarriageEntity leader = trainController();
        if (leader == null || leader != this) { if (leader != null) leader.crash(); return; }
        if (crashed) return;
        List<RailwayCarriageEntity> cars = trainCarriages();
        if (cars != null) for (RailwayCarriageEntity car : cars) for (RailwayCarriageEntity copy : car.dimensionalCopies()) {
            BearingContraptionEntity structure = copy.body();
            if (structure == null) continue;
            for (Entity entity : copy.world.loadedEntityList)
                if (entity instanceof EntityPlayer && structure.carriesSeatedPassenger(((EntityPlayer) entity))
                        && !((EntityPlayer) entity).getUniqueID().equals(driver))
                    {
                        EntityPlayer player = (EntityPlayer) entity;
                        com.cogwork.cogworkbridge.content.advancement.AllAdvancements.award(player, "train_crash");
                    }
        }
        EntityPlayerMP operator = manualDriver(world, trainId());
        int input = ((controls & 1) != 0 ? 1 : 0) - ((controls & 2) != 0 ? 1 : 0);
        if (input < 0 && speed * driverDirection < -1E-5D)
            com.cogwork.cogworkbridge.content.advancement.AllAdvancements.award(operator, "train_crash_backwards");
        crashDirection = speed < 0D ? -1 : 1;
        crashed = true;
        schedulePaused = true; route = null; destination = null; previousTrainPath = null; previousRoute = null;
        haltLoadedCarriages();
        if (cars != null) for (RailwayCarriageEntity car : cars) {
            car.crashed = true;
            car.previousCursor = null; car.previousSecondBogeyCursor = null;
        }
        clearDriving();
        if (operator != null) {
            com.cogwork.cogworkbridge.network.ModNetwork.CHANNEL.sendTo(new TrainControlClientPacket(-1), operator);
            operator.sendStatusMessage(new net.minecraft.util.text.TextComponentTranslation("cogworkbridge.train.crashed"), true);
        }
    }

    /** Wrench recovery: find a nearby clear, loaded position on the existing route; never ignore another train. */
    public boolean recoverFromCrash() {
        RailwayCarriageEntity leader = trainController();
        if (leader == null) return false;
        if (leader != this) return leader.recoverFromCrash();
        List<RailwayCarriageEntity> cars = trainCarriages();
        if (!crashed || trainPath == null || cars == null) return false;
        RailwayNetworkData graph = RailwayNetworkData.get(world);
        if (!trainPath.usable(world, graph)) return false;
        TrainPath original = trainPath.copy();
        List<RailwayPortals.Passage> passages = new ArrayList<>();
        for (RailwayCarriageEntity car : cars) passages.add(car.portalPassage);
        for (int attempt = 0; attempt <= 32; attempt++) {
            for (int i = 0; i < cars.size(); i++) {
                cars.get(i).portalPassage = passages.get(i);
                TrainDimensionTransfer.updateRegistration(cars.get(i));
            }
            double distance = attempt == 0 ? 0D : ((attempt + 1) / 2) * .5D * (attempt % 2 == 1 ? -crashDirection : crashDirection);
            trainPath = original.copy();
            double moved = trainPath.advance(world, graph, distance, 0, null, trainId(), false);
            if (Math.abs(moved - distance) > 1E-6D || !placeTrain(graph, cars, false)) continue;
            // Recovery checks the new pose only, not the swept movement away from the crash.
            for (RailwayCarriageEntity car : cars) { car.previousCursor = null; car.previousSecondBogeyCursor = null; }
            if (TrainCollision.findContact(this) != null) continue;
            boolean blocked = false;
            for (RailwayCarriageEntity car : cars) for (RailwayCarriageEntity copy : car.dimensionalCopies()) {
                if (copy.isPortalProxy()) copy.copyPortalPosition(car);
                BearingContraptionEntity structure = copy.body();
                if (structure == null || !structure.canRecoverRailwayAt(copy)) blocked = true;
            }
            if (blocked) continue;
            crashed = false; damageGraceTicks = 10;
            previousTrainPath = null; previousRoute = null; route = null; destination = null;
            for (RailwayCarriageEntity car : cars) {
                car.crashed = false; car.damageGraceTicks = 10;
                for (RailwayCarriageEntity copy : car.dimensionalCopies()) {
                    BearingContraptionEntity structure = copy.body();
                    if (structure != null) structure.setRailwayPortalPose(copy);
                }
            }
            updateTrainOccupation(graph, cars);
            return true;
        }
        for (int i = 0; i < cars.size(); i++) {
            cars.get(i).portalPassage = passages.get(i);
            TrainDimensionTransfer.updateRegistration(cars.get(i));
        }
        trainPath = original; placeTrain(graph, cars, false);
        for (RailwayCarriageEntity car : cars) {
            RailwayCarriageEntity copy = car.portalCopy();
            if (copy != null) copy.copyPortalPosition(car);
        }
        for (RailwayCarriageEntity car : cars) { car.previousCursor = null; car.previousSecondBogeyCursor = null; }
        return false;
    }
    List<RailwayNetworkData.Travel> occupiedTrainPath(RailwayNetworkData graph) {
        return trainPath == null ? ImmutableList.of() : trainPath.occupiedEdges(graph);
    }
    @Nullable public RailwayNetworkData.Travel currentEdge(RailwayNetworkData graph){return cursor==null?null:cursor.edge(graph);}
    public boolean hasCargo(net.minecraft.item.ItemStack filter) {
        if(filter.isEmpty())return true;
        List<RailwayCarriageEntity> carriages = trainCarriages();
        if (carriages == null) return false;
        for (RailwayCarriageEntity carriage : carriages) if (carriage.hasLocalCargo(filter)) return true;
        return false;
    }
    private boolean hasLocalCargo(net.minecraft.item.ItemStack filter) {
        BearingContraptionEntity structure=body();if(structure==null)return false;
        ContraptionItemStorage inventory=new com.cogwork.cogworkbridge.content.logistics.transport.ContraptionItemStorage(structure);
        for(int i=0;i<inventory.getSlots();i++) {
            net.minecraft.item.ItemStack item=inventory.getStackInSlot(i);
            if(!item.isEmpty()&&com.cogwork.cogworkbridge.content.fluids.ListFilterItem.matchesItem(filter,item))return true;
        }
        return false;
    }
    @Nullable static EntityPlayerMP manualDriver(World world, @Nullable UUID train) {
        if (train == null || world.getMinecraftServer() == null) return null;
        for (WorldServer level : world.getMinecraftServer().worlds) {
            Entity entity = level.getEntityFromUuid(train);
            if (entity instanceof RailwayCarriageEntity && !entity.isDead) {
                EntityPlayerMP player = ((RailwayCarriageEntity) entity).activeDriver();
                if (player != null) return player;
            }
        }
        return null;
    }

    public boolean startDriving(EntityPlayerMP player, BlockPos controlsPos) {
        return tryStartDriving(player, controlsPos) == DriveStart.STARTED;
    }

    DriveStart tryStartDriving(EntityPlayerMP player, BlockPos controlsPos) {
        BearingContraptionEntity structure = body();
        RailwayCarriageEntity leader = trainController();
        if (structure == null || leader == null || leader.crashed || leader.trainCarriages() == null)
            return DriveStart.UNAVAILABLE;
        IBlockState state = reachableControls(structure, player, controlsPos);
        Vec3d heading = heading();
        if (state == null || heading == null) return DriveStart.UNAVAILABLE;
        if (leader.driver != null && !leader.driver.equals(player.getUniqueID())) {
            if (leader.activeDriver() != null) return DriveStart.OCCUPIED;
            leader.releaseDriver();
        }
        // FACING points towards the operator; forward is away from that face.
        Vec3d forward=structure.localFacingVectorToWorld(state.getValue(TrainControlsBlock.FACING).getOpposite());
        leader.driverDirection=forward.dotProduct(heading)<0D?-1:1;
        leader.driverControls=controlsPos.toImmutable();
        leader.driver=player.getUniqueID();leader.driverCarriage=getUniqueID();leader.controls=0;
        leader.driverWasSeated = player.getRidingEntity() instanceof SeatEntity;
        leader.cancelManualDocking();leader.nearbyStation=null;leader.nextManualStationSearch=0;
        if(leader.schedule!=null) {
            leader.schedulePaused=true;leader.scheduleWaiting=false;leader.waitTicks=0;leader.waitRuntime.reset();
        }
        leader.route=null;leader.destination=null;leader.destinationStation=null;
        if(leader.dockedStation==null&&Math.abs(leader.speed)<.005D) {
            RailwayTargetTile.Station station=TrainStationNavigation.parkedAt(leader.world,leader);
            if(station!=null)leader.dockAt(station);
        }
        leader.lastInput = leader.world.getTotalWorldTime();
        dataManager.set(DATA_DRIVING_SPEED, (float) leader.speed);
        return DriveStart.STARTED;
    }

    @Nullable private static IBlockState reachableControls(@Nullable BearingContraptionEntity structure,
                                                            EntityPlayerMP player, @Nullable BlockPos pos) {
        if (pos == null || structure == null || player.world != structure.world || !player.isEntityAlive()
                || player.isSpectator() || structure.getContraptionLocalWorld() == null) return null;
        IBlockState state = structure.getContraptionLocalWorld().getBlockState(pos);
        if (!(state.getBlock() instanceof TrainControlsBlock)) return null;
        // Measure reach to the actual carried block, not the MovingWorld entity's bounds.
        // Use the unclipped shape so crossing a portal with the controls still on the
        // other side does not immediately release the driver.
        AxisAlignedBB target = structure.localBlockShapeToWorld(pos, structure.getPartialAngle(1F));
        Vec3d eyes = player.getPositionEyes(1F);
        return target != null && ContraptionInteractionMath.intersectsInteractionReach(player, eyes.x, eyes.y, eyes.z,
                target.minX, target.minY, target.minZ, target.maxX, target.maxY, target.maxZ) ? state : null;
    }

    @Nullable private EntityPlayerMP driverPlayer() {
        MinecraftServer server = world.getMinecraftServer();
        return driver == null || server == null ? null : server.getPlayerList().getPlayerByUUID(driver);
    }

    @Nullable private RailwayCarriageEntity drivingCarriage(EntityPlayerMP player) {
        if (driverCarriage == null || !(player.world instanceof WorldServer)) return null;
        Entity entity = ((WorldServer) player.world).getEntityFromUuid(driverCarriage);
        return entity instanceof RailwayCarriageEntity && !entity.isDead ? (RailwayCarriageEntity) entity : null;
    }

    private boolean driverAtControls(EntityPlayerMP player) {
        if (driverWasSeated && !(player.getRidingEntity() instanceof SeatEntity)) return false;
        RailwayCarriageEntity carriage = drivingCarriage(player);
        return carriage != null && reachableControls(carriage.body(), player, driverControls) != null;
    }

    @Nullable private EntityPlayerMP activeDriver() {
        EntityPlayerMP player = driverPlayer();
        return player != null && world.getTotalWorldTime() - lastInput <= DRIVER_TIMEOUT && driverAtControls(player)
                ? player : null;
    }

    public boolean input(EntityPlayerMP player,int mask) {
        RailwayCarriageEntity leader = trainController();
        if(leader==null||leader.driver==null||!leader.driver.equals(player.getUniqueID())
                ||!getUniqueID().equals(leader.driverCarriage))return false;
        if (leader.world.getTotalWorldTime() - leader.lastInput > DRIVER_TIMEOUT || !leader.driverAtControls(player)) {
            leader.releaseDriver();
            return false;
        }
        leader.driverWasSeated |= player.getRidingEntity() instanceof SeatEntity;
        leader.controls=mask&63;
        if ((mask & 32) != 0 && world.getTotalWorldTime() - leader.lastHonk >= 10) {
            leader.lastHonk = world.getTotalWorldTime();
            leader.honk(player);
        }
        leader.lastInput = leader.world.getTotalWorldTime();
        // Use the input heartbeat to sample the leader, even when the driver is in another carriage.
        dataManager.set(DATA_DRIVING_SPEED, (float) leader.speed);
        return true;
    }
    private void honk(EntityPlayerMP player) {
        List<RailwayCarriageEntity> cars = trainCarriages();
        if (cars == null) return;
        for (RailwayCarriageEntity car : cars) {
            BearingContraptionEntity structure = car.body();
            if (structure == null || structure.getContraption() == null) continue;
            for (BearingContraption.Snapshot snapshot : structure.getContraption().blocks().values()) {
                if (!(snapshot.state().getBlock() instanceof com.cogwork.cogworkbridge.content.fluids.whistle.SteamWhistleBlock)) continue;
                net.minecraft.nbt.NBTTagCompound data = snapshot.tileData();
                int size = data == null ? 1 : data.getInteger("Size");
                int pitch = data == null ? 0 : data.getInteger("Pitch");
                net.minecraft.util.SoundEvent sound = size == 0 ? com.cogwork.cogworkbridge.registry.AllSounds.WHISTLE_HIGH
                        : size == 2 ? com.cogwork.cogworkbridge.registry.AllSounds.WHISTLE_LOW : com.cogwork.cogworkbridge.registry.AllSounds.WHISTLE;
                Vec3d at = structure.localBlockCenterToWorld(structure.localPos(snapshot));
                car.world.playSound(null, at.x, at.y, at.z, sound, net.minecraft.util.SoundCategory.BLOCKS, 4F, (float) Math.pow(2D, -pitch / 12D));
                com.cogwork.cogworkbridge.content.advancement.AllAdvancements.award(player, "train_whistle");
                return;
            }
        }
    }
    public void stopDriving(EntityPlayerMP player){
        RailwayCarriageEntity leader = trainController();
        if(leader!=null && player.getUniqueID().equals(leader.driver) && getUniqueID().equals(leader.driverCarriage)) {
            dataManager.set(DATA_DRIVING_SPEED, 0F);
            leader.clearDriving();
        }
    }

    private void releaseDriver() {
        EntityPlayerMP player = driverPlayer();
        RailwayCarriageEntity carriage = player == null ? null : drivingCarriage(player);
        clearDriving();
        if (carriage != null && player.connection != null) {
            carriage.dataManager.set(DATA_DRIVING_SPEED, 0F);
            ModNetwork.CHANNEL.sendTo(new TrainControlClientPacket(carriage.getEntityId()), player);
        }
    }

    private void clearDriving(){
        cancelManualDocking();nearbyStation=null;nextManualStationSearch=0;
        driver=null;driverCarriage=null;driverControls=null;driverDirection=1;controls=0;driverWasSeated=false;
    }
    private void cancelManualDocking() {
        if(manualDocking){route=null;destination=null;destinationStation=null;}
        manualDocking=false;
    }
    void dockAt(RailwayTargetTile.Station station) {
        dockedStation=station.getPos().toImmutable();dockedDimension=station.getWorld().provider.getDimension();
    }
    private void stationPrompt(String key,Object... arguments) {
        EntityPlayerMP player=world.getMinecraftServer().getPlayerList().getPlayerByUUID(driver);
        if(player!=null)player.sendStatusMessage(new net.minecraft.util.text.TextComponentTranslation(
                "cogworkbridge.train."+key,arguments),true);
    }
    private double manualStationControl(RailwayNetworkData graph,double desired,double maximum,int steering) {
        if(driver==null)return desired;
        long now=world.getTotalWorldTime();boolean hold=(controls&16)!=0;
        if(dockedStation!=null) {
            TileEntity tile=dockedDimension==world.provider.getDimension()&&world.isBlockLoaded(dockedStation)
                    ?world.getTileEntity(dockedStation):null;
            if(!(tile instanceof RailwayTargetTile.Station)||((RailwayTargetTile.Station) tile).stoppedTrain()!=this)dockedStation=null;
            else {
                RailwayTargetTile.Station station = (RailwayTargetTile.Station) tile;
                if(!hold&&((controls&1)!=0||(controls&2)!=0)) {
                stationPrompt("departing_from",station.name());dockedStation=null;
            } else {
                if(now%5==0)stationPrompt("arrived_at",station.name());
                speed=0D;return 0D;
            }
            }
        }
        if(manualDocking) {
            World level=stationWorld();
            TileEntity stationCandidate;
            if(!hold||level==null||destinationStation==null||!level.isBlockLoaded(destinationStation)
                    ||!((stationCandidate = level.getTileEntity(destinationStation)) instanceof RailwayTargetTile.Station)
                    ||((RailwayTargetTile.Station) stationCandidate).assembling()||!((RailwayTargetTile.Station) stationCandidate).hasValidTarget()
                    ||nearbyStation==null||!nearbyStation.station().track().equals(((RailwayTargetTile.Station) stationCandidate).target())
                    ||nearbyStation.station().front()!=((RailwayTargetTile.Station) stationCandidate).front()) {
                cancelManualDocking();nearbyStation=null;nextManualStationSearch=0;
            } else {
                RailwayTargetTile.Station station = (RailwayTargetTile.Station) stationCandidate;
                RailwayCarriageEntity present=station.stoppedTrain();
                if(present!=null&&present!=this){cancelManualDocking();nearbyStation=null;}
            }
        }
        if(!manualDocking&&now>=nextManualStationSearch) {
            nextManualStationSearch=now+5;
            int direction=Math.abs(speed)>1E-5D?(speed>0D?1:-1):desired!=0D?(desired>0D?1:-1):driverDirection;
            TrackCursor leading=trainPath==null?cursor:trainPath.at(graph,direction>0?trainPath.span():0D);
            boolean hadStation=nearbyStation!=null;
            nearbyStation=leading==null?null:TrainStationNavigation.find(world,graph,leading,direction,steering,speed,trainId());
            if(nearbyStation==null&&hadStation)stationPrompt("station_canceled");
        }
        if(!manualDocking&&nearbyStation!=null&&hold) {
            // Refresh immediately: the preview may be a few input ticks old.
            nextManualStationSearch=now;
            int direction=nearbyStation.direction();
            TrackCursor leading=trainPath==null?cursor:trainPath.at(graph,direction>0?trainPath.span():0D);
            nearbyStation=leading==null?null:TrainStationNavigation.find(world,graph,leading,direction,steering,speed,trainId());
            if(nearbyStation!=null) {
                route=new ArrayList<>(nearbyStation.route());destination=nearbyStation.arrival();
                destinationStation=nearbyStation.station().owner();destinationDimension=world.provider.getDimension();
                automaticDirection=nearbyStation.direction();manualDocking=true;
            }
        }
        if(manualDocking) {
            double remaining=routeDistance(graph);
            if(!Double.isFinite(remaining)) {
                cancelManualDocking();nearbyStation=null;nextManualStationSearch=0;
                stationPrompt("station_canceled");return 0D;
            }
            if(remaining<1E-6D) {
                speed=0D;dockedStation=destinationStation;dockedDimension=destinationDimension;
                stationPrompt("arrived_at",nearbyStation.station().name());
                cancelManualDocking();nearbyStation=null;return 0D;
            }
            if(now%5==0)stationPrompt("approaching_station",nearbyStation.station().name(),(int)Math.ceil(remaining));
            return automaticDirection*Math.min(maximum,Math.sqrt(2D*.0075D*remaining));
        }
        if(nearbyStation!=null&&now%5==0)stationPrompt("approach_station",
                new net.minecraft.util.text.TextComponentKeybind("key.jump"),nearbyStation.station().name());
        return hold?0D:desired;
    }
    public boolean installSchedule(net.minecraft.item.ItemStack stack) {
        RailwayCarriageEntity leader = trainController();
        if (leader == null) return false;
        if (leader != this) return leader.installSchedule(stack);
        if(schedule!=null||stack.getItem()!=com.cogwork.cogworkbridge.registry.AllItems.SCHEDULE)return false;
        TrainSchedule next=TrainSchedule.fromItem(stack);
        if(next.entries.isEmpty())return false;
        schedule=next;scheduleIndex=next.savedProgress;waitTicks=0;scheduleWaiting=schedulePaused=scheduleFinished=false;speed=0D;waitRuntime.reset();throttle=1D;
        java.util.Arrays.fill(transitTimes,-1);ticksInTransit=0;
        route=null;destination=null;return true;
    }
    public net.minecraft.item.ItemStack removeSchedule() {
        RailwayCarriageEntity leader = trainController();
        if (leader == null) return net.minecraft.item.ItemStack.EMPTY;
        if (leader != this) return leader.removeSchedule();
        if(schedule==null)return net.minecraft.item.ItemStack.EMPTY;
        net.minecraft.item.ItemStack stack=new net.minecraft.item.ItemStack(com.cogwork.cogworkbridge.registry.AllItems.SCHEDULE);
        schedule.savedProgress=scheduleFinished?0:scheduleIndex;schedule.save(stack);schedule=null;route=null;destination=null;controls=0;waitRuntime.reset();return stack;
    }
    private boolean plan(RailwayNetworkData graph) {
        if(schedule==null||cursor==null||scheduleIndex>=schedule.entries.size())return false;
        TrainSchedule.Entry entry=schedule.entries.get(scheduleIndex);String filter=entry.destination();
        double best=Double.POSITIVE_INFINITY;List<RailwayNetworkData.Travel> chosen=null;
        RailwayNetworkData.Node goal=null;net.minecraft.util.math.BlockPos chosenStation=null;int direction=0,chosenDimension=world.provider.getDimension();
        for(WorldServer level:world.getMinecraftServer().worlds)for(RailwayNetworkData.Target station:RailwayNetworkData.get(level).targets()) {
            if(!"station".equals(station.kind()))continue;
            TileEntity tileCandidate;
            if(level.isBlockLoaded(station.owner())&&(tileCandidate = level.getTileEntity(station.owner())) instanceof RailwayTargetTile.Station
                    &&(((RailwayTargetTile.Station) tileCandidate).assembling()||((RailwayTargetTile.Station) tileCandidate).trainPresent()&&((RailwayTargetTile.Station) tileCandidate).stoppedTrain()!=this))continue;
            MailboxNetwork mail=com.cogwork.cogworkbridge.content.logistics.port.MailboxNetwork.get(level);
            if(entry.instruction==TrainSchedule.Instruction.FETCH_PACKAGES&&!mail.offers(station.owner(),filter))continue;
            if(entry.instruction==TrainSchedule.Instruction.DELIVER_PACKAGES&&!mail.accepts(station.owner(),this))continue;
            if(entry.instruction==TrainSchedule.Instruction.DESTINATION&&!TrainSchedule.matches(filter,station.name()))continue;
            RailwayNetworkData.Node end=RailwayNetworkData.get(level).stationArrival(station);if(end==null)continue;
            for(int sign:new int[]{1,-1}) {
                if(!hasConductor(sign))continue;
                TrackCursor leading = trainPath == null ? cursor : trainPath.at(graph, sign > 0 ? trainPath.span() : 0D);
                if (leading == null) continue;
                RailwayNetworkData.Travel current=leading.edge(graph);if(current==null)continue;
                RailwayNetworkData.Node start=sign>0?leading.to():leading.from();
                RailwayNetworkData.Travel initial=sign>0?current:TrainStationNavigation.reverse(current);
                List<RailwayNetworkData.Travel> candidate=current.dimension()==level.provider.getDimension()
                        ?RailwayNetworkData.get(level).route(start,end,initial,station)
                        :RailwayPortals.route(world,current.dimension(),start,level.provider.getDimension(),end);
                if(candidate.isEmpty()&&current.dimension()==level.provider.getDimension()&&!start.equals(end))
                    candidate=RailwayPortals.route(world,current.dimension(),start,level.provider.getDimension(),end);
                if(candidate.isEmpty()&&(!start.equals(end)||current.dimension()!=level.provider.getDimension()))continue;
                if(!candidate.isEmpty()) {
                    RailwayNetworkData.Travel first=candidate.get(0);
                    RailwayNetworkData.Node previous=sign>0?leading.from():leading.to();
                    if(first.dimension()==current.dimension()&&first.to().equals(previous)&&first.track().equals(current.track()))continue;
                }
                RailwayNetworkData.Travel incoming=candidate.isEmpty()?initial:candidate.get(candidate.size()-1);
                if(!RailwayNetworkData.get(level).stationApproach(station,incoming))continue;
                double distance=current.length()*(sign>0?1D-leading.progress():leading.progress());
                for(RailwayNetworkData.Travel edge:candidate)distance+=edge.length();
                if(distance<best){best=distance;chosen=new ArrayList<>(candidate);goal=end;chosenStation=station.owner();direction=sign;chosenDimension=level.provider.getDimension();}
            }
        }
        if(chosen==null) {
            if(entry.instruction==TrainSchedule.Instruction.FETCH_PACKAGES) {
                boolean available=false;for(WorldServer level:world.getMinecraftServer().worlds)for(RailwayNetworkData.Target station:RailwayNetworkData.get(level).targets())
                    if(station.kind().equals("station")&&com.cogwork.cogworkbridge.content.logistics.port.MailboxNetwork.get(level).offers(station.owner(),filter))available=true;
                if(!available)advanceSchedule();
            }
            return false;
        }
        route=chosen;destination=goal;destinationStation=chosenStation;destinationDimension=chosenDimension;automaticDirection=direction;
        ticksInTransit=0;routeStartedDistance=best;return true;
    }
    private double routeDistance(RailwayNetworkData graph) {
        if(cursor==null||route==null||destination==null)return Double.POSITIVE_INFINITY;
        TrackCursor leading = trainPath == null ? cursor
                : trainPath.at(graph, automaticDirection > 0 ? trainPath.span() : 0D);
        if (leading == null) return Double.POSITIVE_INFINITY;
        RailwayNetworkData.Travel edge=leading.edge(graph);if(edge==null)return Double.POSITIVE_INFINITY;
        if(route.isEmpty()&&edge.dimension()==destinationDimension) {
            Vec3d position=leading.position(graph);
            if(position!=null&&position.squareDistanceTo(destination.position())<1E-10D)return 0D;
        }
        double distance=edge.length()*(automaticDirection>0?1D-leading.progress():leading.progress());
        for(RailwayNetworkData.Travel part:route)distance+=part.length();
        return distance;
    }
    private void advanceSchedule() {
        if(schedule==null)return;
        scheduleIndex++;
        if(scheduleIndex>=schedule.entries.size()) {
            if(schedule.cyclic)scheduleIndex=0;
            else {scheduleIndex=schedule.entries.size()-1;schedulePaused=true;scheduleFinished=true;}
        }
        scheduleWaiting=false;route=null;destination=null;destinationStation=null;nextRouteAttempt=0;waitRuntime.reset();
    }
    boolean legacyCargoFull() { return conditionMet(TrainSchedule.Condition.CARGO_FULL); }
    private void immediateInstructions() {
        if(schedule==null)return;
        for(int guard=0;guard<TrainSchedule.MAX_ENTRIES&&!schedulePaused;guard++) {
            TrainSchedule.Entry e=schedule.entries.get(scheduleIndex);
            if(e.instruction==TrainSchedule.Instruction.RENAME) {runTitle=e.text;advanceSchedule();}
            else if(e.instruction==TrainSchedule.Instruction.THROTTLE) {throttle=e.value/100D;advanceSchedule();}
            else if(e.instruction==TrainSchedule.Instruction.DELIVER_PACKAGES&&!TrainCargo.hasPackages(this))advanceSchedule();
            else break;
        }
    }
    private boolean conditionMet(TrainSchedule.Condition condition) {
        if(condition==TrainSchedule.Condition.DELAY)return true;
        if(condition==TrainSchedule.Condition.REDSTONE)
            return destinationStation!=null&&world.isBlockLoaded(destinationStation)&&world.isBlockPowered(destinationStation);
        List<RailwayCarriageEntity> carriages = trainCarriages();
        if (carriages == null) return false;
        if(condition==TrainSchedule.Condition.PLAYER) {
            for (RailwayCarriageEntity carriage : carriages) for(Entity entity:carriage.world.loadedEntityList)
                if(entity instanceof com.cogwork.cogworkbridge.content.decoration.SeatEntity)
                        {
                            com.cogwork.cogworkbridge.content.decoration.SeatEntity seat = (com.cogwork.cogworkbridge.content.decoration.SeatEntity) entity;
                            if (carriage.body() != null && seat.belongsTo(carriage.body()))
                            for(Entity passenger:seat.getPassengers())if(passenger instanceof EntityPlayer)return true;
                        }
            return false;
        }
        int slots = 0;
        for (RailwayCarriageEntity carriage : carriages) {
            BearingContraptionEntity structure = carriage.body();
            if (structure == null) return false;
            ContraptionItemStorage inventory=new com.cogwork.cogworkbridge.content.logistics.transport.ContraptionItemStorage(structure);
            slots += inventory.getSlots();
            for(int slot=0;slot<inventory.getSlots();slot++) {
                net.minecraft.item.ItemStack item=inventory.getStackInSlot(slot);
                if(condition==TrainSchedule.Condition.CARGO_EMPTY&&!item.isEmpty())return false;
                if(condition==TrainSchedule.Condition.CARGO_FULL&&(item.isEmpty()
                        ||item.getCount()<Math.min(item.getMaxStackSize(),inventory.getSlotLimit(slot))))return false;
            }
        }
        return condition != TrainSchedule.Condition.CARGO_FULL || slots > 0;
    }
    @Override public void onUpdate() {
        if(world.isRemote){super.onUpdate();return;}
        if(portalProxy)return;
        if(portalPending)return;
        if (trainLeader != null && !trainLeader.equals(getUniqueID())) return;
        if (driver != null && activeDriver() == null) releaseDriver();
        if (damageGraceTicks > 0) damageGraceTicks--;
        if (crashed) {
            if (!couplingsInitialized) initializeCouplings(trainCarriages());
            haltLoadedCarriages();
            return;
        }
        prevPosX=posX;prevPosY=posY;prevPosZ=posZ;
        if(cursor==null){motionX=motionY=motionZ=0D;return;}
        RailwayNetworkData graph=RailwayNetworkData.get(world);
        List<RailwayCarriageEntity> carriages = null;
        if (trainLeader != null) {
            carriages = trainCarriages();
            // Populate links for trains saved before couplers were added.
            initializeCouplings(carriages);
            if (trainPath == null || carriages == null || !trainPath.usable(world, graph)) {
                haltLoadedCarriages();
                return;
            }
            boolean blocked = false;
            if (previousTrainPath != null) for (RailwayCarriageEntity carriage : carriages) {
                BearingContraptionEntity structure = carriage.body();
                if (carriage.expectedPosition != null
                        && carriage.getPositionVector().squareDistanceTo(carriage.expectedPosition) > 1E-6D
                        || structure != null && structure.isStalled()) { blocked = true; break; }
            }
            if (blocked) {
                trainPath = previousTrainPath; previousTrainPath = null;
                if (previousRoute != null) route = previousRoute;
                speed = 0D;
                placeTrain(graph, carriages, false);
                updateTrainOccupation(graph,carriages);
                return;
            }
        }
        if(expectedPosition!=null&&getPositionVector().squareDistanceTo(expectedPosition)>1E-6D) {
            if(previousCursor!=null)cursor=previousCursor;
            if(previousRoute!=null)route=previousRoute;
            speed=0D;
        }
        Vec3d at=cursor.position(graph);
        World cursorWorld=cursor.world(world);
        if(at==null||cursorWorld==null||!cursorWorld.isBlockLoaded(cursor.track())){speed=0D;motionX=motionY=motionZ=0D;return;}
        int direction=driverDirection*(((controls&1)!=0?1:0)-((controls&2)!=0?1:0));
        TrackCursor speedCursor = trainPath == null ? cursor : trainPath.at(graph, speed >= 0D ? trainPath.span() : 0D);
        double max=speedCursor!=null&&speedCursor.edge(graph)!=null&&speedCursor.edge(graph).curve()!=null?.525D:MAX_STRAIGHT_SPEED;
        double desired=direction*max;
        int steering=driverDirection*(((controls&8)!=0?1:0)-((controls&4)!=0?1:0));
        if(speed<0D||speed==0D&&direction<0)steering=-steering;
        desired=manualStationControl(graph,desired,max,steering);
        if(driver==null&&schedule!=null&&!schedulePaused)immediateInstructions();
        boolean automatic=driver==null&&schedule!=null&&!schedulePaused;
        if(automatic)max*=throttle;
        double remaining=Double.POSITIVE_INFINITY;
        if(automatic) {
            desired=0D;
            if(scheduleWaiting) {
                if(destinationStation!=null&&world.getTotalWorldTime()%5==0) {
                    World targetWorld=stationWorld();
                    if(targetWorld!=null)
                        com.cogwork.cogworkbridge.content.logistics.port.MailboxNetwork.get(targetWorld).exchange(targetWorld,destinationStation,this);
                }
                if(waitRuntime.tick(this,schedule.entries.get(scheduleIndex)))advanceSchedule();
            } else {
                if(route!=null)ticksInTransit=Math.min(Integer.MAX_VALUE-1,ticksInTransit+1);
                if(route==null&&world.getTotalWorldTime()>=nextRouteAttempt) {
                    nextRouteAttempt=world.getTotalWorldTime()+40;
                    plan(graph);
                }
                remaining=routeDistance(graph);
                if(remaining<1E-6D) {
                    if(ticksInTransit>0)transitTimes[scheduleIndex]=transitTimes[scheduleIndex]>0?(transitTimes[scheduleIndex]+ticksInTransit)/2:ticksInTransit;
                    speed=0D;scheduleWaiting=true;waitTicks=0;waitRuntime.reset();
                    dockedStation=destinationStation;dockedDimension=destinationDimension;
                } else if(Double.isFinite(remaining))
                    desired=automaticDirection*Math.min(max,Math.sqrt(2D*.0075D*remaining));
            }
            if(!hasConductor(automaticDirection==0?1:automaticDirection))desired=0D;
        }
        speed+=Math.max(-.0075D,Math.min(.0075D,desired-speed));
        boolean navigating=automatic||manualDocking;
        if(manualDocking)remaining=routeDistance(graph);
        if(navigating&&!Double.isFinite(remaining))speed=0D;
        if(Math.abs(speed)<1E-5D)speed=0D;
        if(speed!=0D)dockedStation=null;
        previousCursor=cursor.copy();
        previousRoute=route==null?null:new ArrayList<>(route);
        // Junction tangents follow motion, but left/right stay relative to the cab.
        double requested=navigating&&Double.isFinite(remaining)
                ?Math.copySign(Math.min(Math.abs(speed),remaining),speed):speed;
        if (trainPath != null) {
            previousTrainPath = trainPath.copy();
            double moved = trainPath.advance(world, graph, requested, steering, navigating ? route : null, trainId());
            if (Math.abs(moved-requested)>1E-6D) speed=0D;
            if (!placeTrain(graph, carriages, Math.abs(moved)>1E-8D)) {
                trainPath=previousTrainPath;previousTrainPath=null;speed=0D;
                if(previousRoute!=null)route=previousRoute;
                placeTrain(graph,carriages,false);
            }
            if (Math.abs(moved) <= 1E-8D) previousTrainPath = null;
            updateTrainOccupation(graph,carriages);
            TrainCollision.tick(this);
            return;
        }
        double moved=cursor.advance(world,graph,requested,steering,navigating?route:null,getUniqueID());
        if(Math.abs(moved-requested)>1E-6D)speed=0D;
        Vec3d next=cursor.position(graph);
        if(next==null){cursor=previousCursor;speed=0D;next=at;}
        next=physicalPosition(cursor,next);
        if(next==null){portalFailed();return;}
        motionX=next.x-posX;motionY=next.y-posY;motionZ=next.z-posZ;
        collisionMotionTick = Math.abs(motionX)+Math.abs(motionY)+Math.abs(motionZ)>1E-8D
                ? world.getTotalWorldTime() : Long.MIN_VALUE;
        setPosition(next.x,next.y,next.z);expectedPosition=next;
        if(Math.abs(motionX)+Math.abs(motionY)+Math.abs(motionZ)>1E-8D)velocityChanged=true;
        graph.updateOccupation(this);
        TrainCollision.tick(this);
    }
    @Override public void setDead() {
        if(!world.isRemote&&!portalProxy&&!portalPending&&trainId().equals(getUniqueID()))RailwayDisplayData.remove(this);
        if(!world.isRemote&&!portalProxy&&world.getMinecraftServer()!=null)for(WorldServer level:world.getMinecraftServer().worlds)RailwayNetworkData.get(level).removeOccupation(getUniqueID());
        super.setDead();
        TrainDimensionTransfer.removed(this);
    }
    @Override public boolean canBeCollidedWith(){return false;}
    @Override public boolean processInitialInteract(EntityPlayer player,EnumHand hand){return false;}
    @Override public boolean attackEntityFrom(DamageSource source,float amount){return false;}
    @Override protected void writeEntityToNBT(NBTTagCompound tag){
        super.writeEntityToNBT(tag);if(cursor!=null)tag.setTag("TrackCursor",cursor.write());
        tag.setBoolean("TrainCrashed", crashed); tag.setInteger("CrashDirection", crashDirection);
        if(dockedStation!=null){tag.setLong("DockedStation",dockedStation.toLong());tag.setInteger("DockedDimension",dockedDimension);}
        if(bodyId!=null)tag.setUniqueId("CarriageBody",bodyId);
        if(coupling!=null)tag.setTag("CarriageCoupling",coupling.write());
        if(portalPassage!=null)tag.setTag("PortalPassage",portalPassage.write());
        tag.setBoolean("PortalProxy",portalProxy);if(portalBodyId!=null)tag.setUniqueId("PortalBody",portalBodyId);
        if(secondBogeyCursor!=null)tag.setTag("SecondBogeyCursor",secondBogeyCursor.write());
        if (trainLeader != null) {
            tag.setUniqueId("TrainLeader", trainLeader);
            tag.setDouble("TrainOffset", trainOffset);
            tag.setDouble("SecondBogeyOffset", secondBogeyOffset);
            if (trainPath != null) tag.setTag("TrainPath", trainPath.write());
            NBTTagList members = new NBTTagList();
            for (UUID id : trainMembers) {
                NBTTagCompound member = new NBTTagCompound();member.setUniqueId("Id", id);members.appendTag(member);
            }
            tag.setTag("TrainMembers", members);
        }
        if(schedule!=null) {
            tag.setTag("Schedule",schedule.write());tag.setInteger("ScheduleIndex",scheduleIndex);
            tag.setInteger("ScheduleWait",waitTicks);tag.setBoolean("ScheduleWaiting",scheduleWaiting);
            tag.setBoolean("SchedulePaused",schedulePaused);
            tag.setBoolean("ScheduleFinished",scheduleFinished);
            tag.setTag("WaitGroups",waitRuntime.write());
            if(destinationStation!=null)tag.setLong("ScheduleStation",destinationStation.toLong());
            tag.setInteger("ScheduleDimension",destinationDimension);
        }
        tag.setString("RunTitle",runTitle);tag.setDouble("Throttle",throttle);
        tag.setIntArray("TransitTimes",transitTimes);tag.setInteger("TicksInTransit",ticksInTransit);
    }
    @Override protected void readEntityFromNBT(NBTTagCompound tag){
        super.readEntityFromNBT(tag);cursor=tag.hasKey("TrackCursor",10)?TrackCursor.read(tag.getCompoundTag("TrackCursor")):null;
        crashed=tag.getBoolean("TrainCrashed");crashDirection=tag.getInteger("CrashDirection")<0?-1:1;damageGraceTicks=10;
        portalPassage=tag.hasKey("PortalPassage",10)?RailwayPortals.Passage.read(tag.getCompoundTag("PortalPassage")):null;
        portalProxy=tag.getBoolean("PortalProxy");portalBodyId=tag.hasUniqueId("PortalBody")?tag.getUniqueId("PortalBody"):null;
        runTitle=tag.getString("RunTitle");throttle=tag.hasKey("Throttle")?Math.max(0,Math.min(1,tag.getDouble("Throttle"))):1D;
        int[] savedTransits=tag.getIntArray("TransitTimes");java.util.Arrays.fill(transitTimes,-1);
        for(int i=0;i<Math.min(savedTransits.length,transitTimes.length);i++)transitTimes[i]=Math.max(-1,savedTransits[i]);
        ticksInTransit=Math.max(0,tag.getInteger("TicksInTransit"));
        waitRuntime.read(tag.getTagList("WaitGroups",10));
        destinationDimension=tag.hasKey("ScheduleDimension")?tag.getInteger("ScheduleDimension"):world.provider.getDimension();
        bodyId=tag.hasUniqueId("CarriageBody")?tag.getUniqueId("CarriageBody"):null;speed=0D;
        dataManager.set(DATA_COUPLING, tag.getCompoundTag("CarriageCoupling"));
        couplingsInitialized = false;
        trainLeader=tag.hasUniqueId("TrainLeader")?tag.getUniqueId("TrainLeader"):null;
        trainOffset=tag.getDouble("TrainOffset");
        secondBogeyOffset=tag.hasKey("SecondBogeyOffset")?tag.getDouble("SecondBogeyOffset"):-1D;
        if (!Double.isFinite(trainOffset) || trainOffset < 0D) trainOffset=0D;
        if (!Double.isFinite(secondBogeyOffset)) secondBogeyOffset=-1D;
        trainPath=tag.hasKey("TrainPath",10)?TrainPath.read(tag.getCompoundTag("TrainPath")):null;
        trainMembers.clear();
        NBTTagList members=tag.getTagList("TrainMembers",10);
        for(int i=0;i<members.tagCount()&&i<20;i++) {
            NBTTagCompound member=members.getCompoundTagAt(i);
            if(member.hasUniqueId("Id"))trainMembers.add(member.getUniqueId("Id"));
        }
        secondBogeyCursor=tag.hasKey("SecondBogeyCursor",10)?TrackCursor.read(tag.getCompoundTag("SecondBogeyCursor")):null;previousTrainPath=null;clearDriving();
        schedule=tag.hasKey("Schedule",10)?TrainSchedule.read(tag.getCompoundTag("Schedule")):null;
        if(schedule!=null&&schedule.entries.isEmpty())schedule=null;
        if(schedule!=null) {
            scheduleIndex=Math.max(0,Math.min(schedule.entries.size()-1,tag.getInteger("ScheduleIndex")));
            waitTicks=Math.max(0,Math.min(TrainSchedule.MAX_WAIT,tag.getInteger("ScheduleWait")));
            scheduleWaiting=tag.getBoolean("ScheduleWaiting");schedulePaused=tag.getBoolean("SchedulePaused");
            scheduleFinished=tag.getBoolean("ScheduleFinished");
            destinationStation=tag.hasKey("ScheduleStation")?net.minecraft.util.math.BlockPos.fromLong(tag.getLong("ScheduleStation")):null;
        }
        route=null;destination=null;
        dockedStation=tag.hasKey("DockedStation")?BlockPos.fromLong(tag.getLong("DockedStation")):null;
        dockedDimension=tag.getInteger("DockedDimension");
    }
    NBTTagList displayPredictions() {
        NBTTagList result=new NBTTagList();if(schedule==null||schedulePaused)return result;
        int time=0;String title=runTitle;
        for(int offset=0;offset<schedule.entries.size();offset++) {
            int index=(scheduleIndex+offset)%schedule.entries.size();if(offset>0&&index==0&&!schedule.cyclic)break;
            TrainSchedule.Entry entry=schedule.entries.get(index);
            if(entry.instruction==TrainSchedule.Instruction.RENAME){title=entry.text;continue;}
            if(entry.instruction==TrainSchedule.Instruction.THROTTLE)continue;
            String name=entry.text;
            if(offset==0&&destinationStation!=null) {
                World targetWorld=stationWorld();
                if(targetWorld!=null)for(RailwayNetworkData.Target station:RailwayNetworkData.get(targetWorld).targets())
                    if(station.kind().equals("station")&&station.owner().equals(destinationStation)){name=station.name();break;}
                double distance=routeDistance(RailwayNetworkData.get(world));
                time=scheduleWaiting?0:Double.isFinite(distance)?(int)Math.min(Integer.MAX_VALUE/4,distance/Math.max(.05,Math.min(1.05*throttle,.7875))*2):-1;
                if(!scheduleWaiting&&time>=0&&transitTimes[index]>0&&routeStartedDistance>0)
                    time=(time+(int)(transitTimes[index]*Math.min(1,distance/routeStartedDistance)))/2;
            } else {
                if(entry.instruction!=TrainSchedule.Instruction.DESTINATION)continue;
                if(time>=0)time=transitTimes[index]<0?-1:time+transitTimes[index];
            }
            NBTTagCompound p=new NBTTagCompound();p.setString("Destination",name);p.setInteger("Ticks",time);p.setString("Name",trainName());
            String displayTitle=title;
            if(StringChecks.isBlank(displayTitle))for(int j=1;j<schedule.entries.size();j++) {
                TrainSchedule.Entry upcoming=schedule.entries.get((index+j)%schedule.entries.size());
                if(upcoming.instruction==TrainSchedule.Instruction.DESTINATION){displayTitle=upcoming.text.replace("*","").trim();break;}
            }
            p.setString("Title",displayTitle);result.appendTag(p);
            int stay=-1;
            for(List<TrainSchedule.Wait> group:entry.groups) {int sum=0;boolean known=true;for(TrainSchedule.Wait wait:group){if(wait.type!=TrainSchedule.Condition.DELAY){known=false;break;}sum+=wait.value;}if(known){stay=sum;break;}}
            if(stay<0)break;
            if(time>=0)time+=stay;
        }
        return result;
    }
}
