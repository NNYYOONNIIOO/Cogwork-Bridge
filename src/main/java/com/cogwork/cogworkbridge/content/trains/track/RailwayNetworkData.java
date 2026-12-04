package com.cogwork.cogworkbridge.content.trains.track;

import net.minecraft.tileentity.TileEntity;
import java.util.Objects;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldServer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.WorldSavedData;
import javax.annotation.Nullable;
import java.util.*;

/** Dimension-local graph of track endpoints, crossing axes and curved connections. */
public final class RailwayNetworkData extends WorldSavedData {
    private static final String NAME="cogworkbridge_railway_graph";
    private static final int MAX_TRACKS=1000000;
    private final Map<BlockPos,TrackRecord> tracks=new HashMap<>();
    private final Map<BlockPos,Target> targets=new HashMap<>();
    private final Map<Node,List<Travel>> graph=new HashMap<>();
    private final Map<SectionKey,Section> sections=new HashMap<>();
    private final Map<Node,List<Target>> signalBoundaries=new HashMap<>();
    private boolean signalIndexDirty=true;
    private final Map<Long,List<Travel>> spatialEdges=new HashMap<>();
    private final Map<UUID,Set<EdgeKey>> occupied=new HashMap<>();
    private final Map<UUID,UUID> occupationTrain=new HashMap<>();
    private boolean rebuild=true;
    private transient World contextWorld;
    public World world() { return contextWorld; }
    public int dimension() { return contextWorld==null?0:contextWorld.provider.getDimension(); }
    public RailwayNetworkData forDimension(int dimension) {
        if(dimension==dimension())return this;
        MinecraftServer server=contextWorld==null?null:contextWorld.getMinecraftServer();WorldServer level=server==null?null:server.getWorld(dimension);
        return level==null?null:get(level);
    }
    public RailwayNetworkData(){this(NAME);}
    public RailwayNetworkData(String name){super(name);}
    public static RailwayNetworkData get(World world){
        MapStorage storage=world.getPerWorldStorage();
        RailwayNetworkData data=(RailwayNetworkData)storage.getOrLoadData(RailwayNetworkData.class,NAME);
        if(data==null){data=new RailwayNetworkData();storage.setData(NAME,data);}
        data.contextWorld=world;
        return data;
    }
    private static final class TrackRecord {
        private final TrackShape shape;
        private final List<TrackCurve> curves;

        private TrackRecord(TrackShape shape, List<TrackCurve> curves) {
            this.shape = shape;
            this.curves = curves;
        }

        public TrackShape shape() { return shape; }
        public List<TrackCurve> curves() { return curves; }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) return true;
            if (!(obj instanceof TrackRecord)) return false;
            TrackRecord other = (TrackRecord) obj;
            return Objects.equals(shape, other.shape)
                    && Objects.equals(curves, other.curves);
        }

        @Override
        public int hashCode() {
            int result = Objects.hashCode(shape);
            return 31 * result + Objects.hashCode(curves);
        }

        @Override
        public String toString() {
            return "TrackRecord[shape=" + shape + ", curves=" + curves + "]";
        }
    }
    /** Devices remain indexed even while their chunk is unloaded. */
    public static final class Target {
        private final BlockPos owner;
        private final BlockPos track;
        private final String kind;
        private final boolean front;
        private final String name;

        public Target(BlockPos owner, BlockPos track, String kind, boolean front, String name) {
            this.owner = owner;
            this.track = track;
            this.kind = kind;
            this.front = front;
            this.name = name;
        }

        public BlockPos owner() { return owner; }
        public BlockPos track() { return track; }
        public String kind() { return kind; }
        public boolean front() { return front; }
        public String name() { return name; }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) return true;
            if (!(obj instanceof Target)) return false;
            Target other = (Target) obj;
            return Objects.equals(owner, other.owner)
                    && Objects.equals(track, other.track)
                    && Objects.equals(kind, other.kind)
                    && front == other.front
                    && Objects.equals(name, other.name);
        }

        @Override
        public int hashCode() {
            int result = Objects.hashCode(owner);
            result = 31 * result + Objects.hashCode(track);
            result = 31 * result + Objects.hashCode(kind);
            result = 31 * result + Boolean.hashCode(front);
            return 31 * result + Objects.hashCode(name);
        }

        @Override
        public String toString() {
            return "Target[owner=" + owner + ", track=" + track + ", kind=" + kind + ", front=" + front
                    + ", name=" + name + "]";
        }
    }
    /** Coordinates are in half-block units; this makes adjoining rail endpoints exact. */
    public static final class Node {
        private final int x;
        private final int y;
        private final int z;

        public Node(int x, int y, int z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }

        public int x() { return x; }
        public int y() { return y; }
        public int z() { return z; }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) return true;
            if (!(obj instanceof Node)) return false;
            Node other = (Node) obj;
            return x == other.x
                    && y == other.y
                    && z == other.z;
        }

        @Override
        public int hashCode() {
            int result = x;
            result = 31 * result + y;
            return 31 * result + z;
        }

        @Override
        public String toString() {
            return "Node[x=" + x + ", y=" + y + ", z=" + z + "]";
        }

        public Vec3d position(){return new Vec3d(x*.5D,y*.5D,z*.5D);}
        public static Node at(Vec3d v){
            return new Node((int)Math.round(v.x*2D),(int)Math.round(v.y*2D),(int)Math.round(v.z*2D));
        }
    }
    public static final class Travel {
        private final Node from;
        private final Node to;
        private final double length;
        private final BlockPos track;
        private final @Nullable TrackCurve curve;
        private final boolean reversed;
        private final int dimension;

        public Travel(Node from, Node to, double length, BlockPos track, @Nullable TrackCurve curve, boolean reversed, int dimension) {
            this.from = from;
            this.to = to;
            this.length = length;
            this.track = track;
            this.curve = curve;
            this.reversed = reversed;
            this.dimension = dimension;
        }

        public Node from() { return from; }
        public Node to() { return to; }
        public double length() { return length; }
        public BlockPos track() { return track; }
        public @Nullable TrackCurve curve() { return curve; }
        public boolean reversed() { return reversed; }
        public int dimension() { return dimension; }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) return true;
            if (!(obj instanceof Travel)) return false;
            Travel other = (Travel) obj;
            return Objects.equals(from, other.from)
                    && Objects.equals(to, other.to)
                    && Double.compare(length, other.length) == 0
                    && Objects.equals(track, other.track)
                    && Objects.equals(curve, other.curve)
                    && reversed == other.reversed
                    && dimension == other.dimension;
        }

        @Override
        public int hashCode() {
            int result = Objects.hashCode(from);
            result = 31 * result + Objects.hashCode(to);
            result = 31 * result + Double.hashCode(length);
            result = 31 * result + Objects.hashCode(track);
            result = 31 * result + Objects.hashCode(curve);
            result = 31 * result + Boolean.hashCode(reversed);
            return 31 * result + dimension;
        }

        @Override
        public String toString() {
            return "Travel[from=" + from + ", to=" + to + ", length=" + length + ", track=" + track + ", curve=" + curve
                    + ", reversed=" + reversed + ", dimension=" + dimension + "]";
        }

        public Vec3d point(double t) {
            double clamped=Math.max(0D,Math.min(1D,t));
            if(curve!=null)return curve.point(curve.parameterAtFraction(reversed?1D-clamped:clamped));
            Vec3d a=from.position(),b=to.position();return a.add(b.subtract(a).scale(clamped));
        }
        public Vec3d tangent(double t) {
            if(curve!=null)return curve.tangent(curve.parameterAtFraction(reversed?1D-t:t)).scale(reversed?-1:1);
            return to.position().subtract(from.position());
        }
    }
    public void update(World world,BlockPos pos) {
        if(world.isRemote)return;
        IBlockState state=world.getBlockState(pos);
        if(!(state.getBlock() instanceof TrackBlock)){remove(pos);return;}
        TileEntity teCandidate;
        List<TrackCurve> curves=(teCandidate = world.getTileEntity(pos)) instanceof TrackTileEntity
                ?new ArrayList<>(((TrackTileEntity) teCandidate).connections()):Collections.emptyList();
        tracks.put(pos.toImmutable(),new TrackRecord(state.getValue(TrackBlock.SHAPE),curves));
        rebuild=true;sections.clear();signalIndexDirty=true;markDirty();
    }
    public void remove(BlockPos pos) {
        if(tracks.remove(pos)!=null){rebuild=true;sections.clear();signalIndexDirty=true;markDirty();}
    }
    public boolean hasTrack(BlockPos pos){return tracks.containsKey(pos);}
    @Nullable public TrackCurve findCurve(BlockPos a,BlockPos b) {
        TrackRecord record=tracks.get(a);
        if(record!=null)for(TrackCurve curve:record.curves)if(curve.other(a).equals(b))return curve;
        record=tracks.get(b);
        if(record!=null)for(TrackCurve curve:record.curves)if(curve.other(b).equals(a))return curve;
        return null;
    }
    public void forgetCurve(TrackCurve curve) {
        boolean changed=false;
        for(BlockPos endpoint:new BlockPos[]{curve.first,curve.second}) {
            TrackRecord record=tracks.get(endpoint);if(record==null)continue;
            List<TrackCurve> remaining=new ArrayList<>(record.curves);
            if(remaining.removeIf(c->c.first.equals(curve.first)&&c.second.equals(curve.second))) {
                tracks.put(endpoint,new TrackRecord(record.shape,remaining));changed=true;
            }
        }
        if(changed){rebuild=true;sections.clear();signalIndexDirty=true;markDirty();}
    }
    public void setTarget(BlockPos owner,BlockPos track,String kind,boolean front,String name) {
        Target next=new Target(owner.toImmutable(),track.toImmutable(),kind,front,name==null?"":name);
        Target old=targets.put(next.owner,next);
        if(!next.equals(old)) {
            if("signal".equals(next.kind)||old!=null&&"signal".equals(old.kind)){sections.clear();signalIndexDirty=true;}
            markDirty();
        }
    }
    public void removeTarget(BlockPos owner) {
        Target old=targets.remove(owner);
        if(old!=null){if("signal".equals(old.kind)){sections.clear();signalIndexDirty=true;}markDirty();}
    }
    public Collection<Target> targets() { return Collections.unmodifiableCollection(targets.values()); }
    public boolean canTarget(BlockPos track,String kind,boolean front) {
        TrackRecord record=tracks.get(track);
        if(record==null||record.shape.junction())return false;
        for(Target target:targets.values()) {
            if(!target.track.equals(track))continue;
            if(!"signal".equals(kind)||!"signal".equals(target.kind)||target.front==front)return false;
        }
        return true;
    }
    public List<Travel> edges(Node node){ensureGraph();return Collections.unmodifiableList(graph.getOrDefault(node,Collections.emptyList()));}
    public Set<Node> nodes(){ensureGraph();return Collections.unmodifiableSet(graph.keySet());}
    /** A crossing shares a location, but its two axes are not a switch. */
    public boolean permitsTransition(BlockPos incoming,Node at,Vec3d tangent,Travel next) {
        TrackRecord record=tracks.get(incoming);
        if(record==null||!record.shape.junction()||!next.track.equals(incoming))return true;
        Node center=Node.at(new Vec3d(incoming.getX()+.5D,incoming.getY(),incoming.getZ()+.5D));
        return !center.equals(at)||tangent.normalize().dotProduct(next.tangent(0D).normalize())>.99D;
    }
    private static final class EdgeKey {
        private final Node first;
        private final Node second;
        private final BlockPos owner;

        private EdgeKey(Node first, Node second, BlockPos owner) {
            this.first = first;
            this.second = second;
            this.owner = owner;
        }

        public Node first() { return first; }
        public Node second() { return second; }
        public BlockPos owner() { return owner; }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) return true;
            if (!(obj instanceof EdgeKey)) return false;
            EdgeKey other = (EdgeKey) obj;
            return Objects.equals(first, other.first)
                    && Objects.equals(second, other.second)
                    && Objects.equals(owner, other.owner);
        }

        @Override
        public int hashCode() {
            int result = Objects.hashCode(first);
            result = 31 * result + Objects.hashCode(second);
            return 31 * result + Objects.hashCode(owner);
        }

        @Override
        public String toString() {
            return "EdgeKey[first=" + first + ", second=" + second + ", owner=" + owner + "]";
        }

        static EdgeKey of(Travel edge) {
            Node a=edge.from,b=edge.to;
            int order=Comparator.comparingInt(Node::x).thenComparingInt(Node::y).thenComparingInt(Node::z).compare(a,b);
            return order<=0?new EdgeKey(a,b,edge.track):new EdgeKey(b,a,edge.track);
        }
    }
    private static final class SectionKey {
        private final BlockPos track;
        private final boolean front;

        private SectionKey(BlockPos track, boolean front) {
            this.track = track;
            this.front = front;
        }

        public BlockPos track() { return track; }
        public boolean front() { return front; }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) return true;
            if (!(obj instanceof SectionKey)) return false;
            SectionKey other = (SectionKey) obj;
            return Objects.equals(track, other.track)
                    && front == other.front;
        }

        @Override
        public int hashCode() {
            int result = Objects.hashCode(track);
            return 31 * result + Boolean.hashCode(front);
        }

        @Override
        public String toString() {
            return "SectionKey[track=" + track + ", front=" + front + "]";
        }
    }
    private static final class Section {
        private final Set<EdgeKey> edges;
        private final Set<BlockPos> exits;
        private final boolean valid;

        private Section(Set<EdgeKey> edges, Set<BlockPos> exits, boolean valid) {
            this.edges = edges;
            this.exits = exits;
            this.valid = valid;
        }

        public Set<EdgeKey> edges() { return edges; }
        public Set<BlockPos> exits() { return exits; }
        public boolean valid() { return valid; }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) return true;
            if (!(obj instanceof Section)) return false;
            Section other = (Section) obj;
            return Objects.equals(edges, other.edges)
                    && Objects.equals(exits, other.exits)
                    && valid == other.valid;
        }

        @Override
        public int hashCode() {
            int result = Objects.hashCode(edges);
            result = 31 * result + Objects.hashCode(exits);
            return 31 * result + Boolean.hashCode(valid);
        }

        @Override
        public String toString() {
            return "Section[edges=" + edges + ", exits=" + exits + ", valid=" + valid + "]";
        }
    }
    private void ensureSignalIndex() {
        if(!signalIndexDirty)return;
        signalBoundaries.clear();
        for(Target target:targets.values())if(target.kind.equals("signal")) {
            TrackRecord record=tracks.get(target.track);if(record==null)continue;
            Node node=Node.at(new Vec3d(target.track.getX()+.5D,
                    target.track.getY()+(record.shape.slope()?.5D:0D),target.track.getZ()+.5D));
            signalBoundaries.computeIfAbsent(node,k->new ArrayList<>()).add(target);
        }
        signalIndexDirty=false;
    }

    /** Cache topology until rails or signal boundaries change; occupancy is read live. */
    private Section section(BlockPos track,boolean front) {
        SectionKey key=new SectionKey(track,front);
        Section cached=sections.get(key);
        if(cached!=null)return cached;
        ensureGraph();TrackRecord record=tracks.get(track);
        if(record==null||record.shape.junction())return new Section(Collections.emptySet(),Collections.emptySet(),false);
        Vec3d center=new Vec3d(track.getX()+.5D,track.getY()+(record.shape.slope()?.5D:0D),track.getZ()+.5D);
        Node start=Node.at(center);Vec3d wanted=record.shape.axis().normalize().scale(front?1D:-1D);
        Travel first=null;
        for(Travel candidate:graph.getOrDefault(start,Collections.emptyList()))
            if(candidate.track.equals(track)&&candidate.tangent(0D).normalize().dotProduct(wanted)>.99D){first=candidate;break;}
        if(first==null)return new Section(Collections.emptySet(),Collections.emptySet(),false);
        ensureSignalIndex();
        Set<Travel> visited=new HashSet<>();Set<EdgeKey> edges=new HashSet<>();Set<BlockPos> exits=new HashSet<>();
        ArrayDeque<Travel> queue=new ArrayDeque<>();queue.add(first);visited.add(first);
        boolean valid=true;
        while(!queue.isEmpty()) {
            Travel incoming=queue.removeFirst();Node node=incoming.to;edges.add(EdgeKey.of(incoming));
            if(visited.size()>65536){valid=false;break;}
            boolean stop=false;
            for(Target boundary:signalBoundaries.getOrDefault(node,Collections.emptyList())) {
                TrackRecord boundaryTrack=tracks.get(boundary.track);
                Vec3d facing=boundaryTrack.shape.axis().normalize().scale(boundary.front?1D:-1D);
                if(incoming.tangent(1D).normalize().dotProduct(facing)>.7D) {
                    exits.add(boundary.owner);stop=true;
                }
            }
            if(stop)continue;
            for(Travel edge:graph.getOrDefault(node,Collections.emptyList())) {
                if(edge.to.equals(incoming.from)&&edge.track.equals(incoming.track))continue;
                TrackRecord crossing=tracks.get(incoming.track);
                if(crossing!=null&&crossing.shape.junction()&&edge.track.equals(incoming.track)
                        &&incoming.tangent(1D).normalize().dotProduct(edge.tangent(0D).normalize())<.99D)continue;
                if(visited.add(edge))queue.addLast(edge);
            }
        }
        Section result=new Section(edges,exits,valid);sections.put(key,result);return result;
    }
    public boolean sectionOccupied(World world,BlockPos track,boolean front) {
        return sectionOccupied(world,track,front,null);
    }
    private boolean sectionOccupied(World world,BlockPos track,boolean front,@Nullable UUID except) {
        Section section=section(track,front);
        if(!section.valid)return true;
        for(Map.Entry<UUID,Set<EdgeKey>> carriage:occupied.entrySet()) {
            if(carriage.getKey().equals(except) || occupationTrain.getOrDefault(carriage.getKey(),carriage.getKey()).equals(except))continue;
            for(EdgeKey edge:carriage.getValue())if(section.edges.contains(edge))return true;
        }
        return false;
    }
    /** Keep the occupied edges when the carriage's chunk is unloaded. */
    public void updateOccupation(RailwayCarriageEntity carriage) {
        ensureGraph();
        Travel current=carriage.currentEdge(this);
        if(current==null)return;
        Set<EdgeKey> edges=new HashSet<>();if(current.dimension()==dimension())edges.add(EdgeKey.of(current));
        for(Travel edge:carriage.occupiedTrainPath(this))if(edge.dimension()==dimension())edges.add(EdgeKey.of(edge));
        com.cogwork.cogworkbridge.content.contraptions.bearing.BearingContraptionEntity body=null;
        for(RailwayCarriageEntity copy:carriage.dimensionalCopies())if(copy.world.provider.getDimension()==dimension()){body=copy.body();break;}
        if(body!=null&&body.dimension==dimension()) {
            AxisAlignedBB box=body.getEntityBoundingBox().grow(.15D,1.25D,.15D);
            int minX=(int)Math.floor(box.minX/16D),maxX=(int)Math.floor(box.maxX/16D);
            int minZ=(int)Math.floor(box.minZ/16D),maxZ=(int)Math.floor(box.maxZ/16D);
            Set<EdgeKey> examined=new HashSet<>();
            if(maxX-minX<=128&&maxZ-minZ<=128)
                for(int x=minX;x<=maxX;x++)for(int z=minZ;z<=maxZ;z++)
                    for(Travel edge:spatialEdges.getOrDefault(ChunkPos.asLong(x,z),Collections.emptyList())) {
                        EdgeKey edgeKey=EdgeKey.of(edge);
                        if(examined.add(edgeKey)&&intersects(edge,box))edges.add(edgeKey);
                    }
        } else if(occupied.containsKey(carriage.getUniqueID()))return;
        UUID id=carriage.getUniqueID();
        boolean changed=!edges.equals(occupied.put(id,edges));
        if(!carriage.trainId().equals(occupationTrain.put(id,carriage.trainId())))changed=true;
        if(changed)markDirty();
    }
    public void removeOccupation(UUID carriage) {
        occupationTrain.remove(carriage);
        if(occupied.remove(carriage)!=null)markDirty();
    }
    public boolean carriageOccupies(UUID carriage,BlockPos track) {
        for(EdgeKey edge:occupied.getOrDefault(carriage,Collections.emptySet()))
            if(edge.owner.equals(track))return true;
        return false;
    }
    public Set<UUID> carriagesAt(BlockPos track) {
        Set<UUID> result=new HashSet<>();
        for(Map.Entry<UUID,Set<EdgeKey>> carriage:occupied.entrySet())
            for(EdgeKey edge:carriage.getValue())if(edge.owner.equals(track)){result.add(carriage.getKey());break;}
        return result;
    }
    private static boolean intersects(Travel edge,AxisAlignedBB box) {
        int steps=edge.curve==null?1:Math.max(4,(int)Math.ceil(edge.length*2D));
        Vec3d previous=edge.point(0D);
        for(int i=1;i<=steps;i++) {
            Vec3d next=edge.point(i/(double)steps);
            if(box.contains(previous)||box.contains(next)||box.calculateIntercept(previous,next)!=null)return true;
            previous=next;
        }
        return false;
    }
    /** A cross signal allows entry only when its section and at least one exit are clear. */
    public boolean signalBlocked(World world,BlockPos track,boolean front,boolean cross) {
        return signalBlocked(world,track,front,cross,null);
    }
    private boolean signalBlocked(World world,BlockPos track,boolean front,boolean cross,@Nullable UUID except) {
        Section section=section(track,front);
        if(!section.valid||sectionOccupied(world,track,front,except))return true;
        if(!cross||section.exits.isEmpty())return false;
        for(BlockPos exit:section.exits) {
            if(!world.isBlockLoaded(exit))continue;
            TileEntity signalCandidate = world.getTileEntity(exit);
            if(signalCandidate instanceof RailwayTargetTile.Signal&&((RailwayTargetTile.Signal) signalCandidate).isGreen())return false;
        }
        return true;
    }
    /** Signals apply only to traffic approaching their selected side. */
    public boolean redSignalAt(World world,Node node,Vec3d travelDirection,@Nullable UUID train) {
        ensureSignalIndex();
        for(Target target:signalBoundaries.getOrDefault(node,Collections.emptyList())) {
            TrackRecord record=tracks.get(target.track);if(record==null)continue;
            Vec3d facing=record.shape.axis().normalize().scale(target.front?1D:-1D);
            if(travelDirection.dotProduct(facing)<.7D)continue;
            if(!world.isBlockLoaded(target.owner))return true;
            TileEntity signalCandidate2 = world.getTileEntity(target.owner);
            if(!(signalCandidate2 instanceof RailwayTargetTile.Signal)
                    ||world.isBlockPowered(target.owner)
                    ||signalBlocked(world,target.track,target.front,((RailwayTargetTile.Signal) signalCandidate2).crossSignal(),train))return true;
        }
        return false;
    }
    @Nullable public Node stationArrival(Target station) {
        if(!"station".equals(station.kind))return null;
        TrackRecord record=tracks.get(station.track);
        if(record==null||record.shape!=TrackShape.XO&&record.shape!=TrackShape.ZO)return null;
        int sign=station.front?1:-1;
        BlockPos arrival=station.track.add(record.shape.x*sign,0,record.shape.z*sign);
        TrackRecord rail=tracks.get(arrival);
        if(rail==null||rail.shape!=record.shape)return null;
        return Node.at(new Vec3d(arrival.getX()+.5D,arrival.getY(),arrival.getZ()+.5D));
    }

    /** A platform is approached against the direction in which its train is assembled. */
    public boolean stationApproach(Target station,Travel incoming) {
        Node arrival=stationArrival(station);
        TrackRecord record=tracks.get(station.track);
        if(arrival==null||!incoming.to.equals(arrival)||incoming.dimension!=dimension())return false;
        Vec3d outward=record.shape.axis().scale(station.front?1D:-1D);
        return incoming.tangent(1D).normalize().dotProduct(outward)<-.5D;
    }

    private void ensureGraph(){
        if(!rebuild)return;
        graph.clear();spatialEdges.clear();
        for(Map.Entry<BlockPos,TrackRecord> entry:tracks.entrySet()) {
            BlockPos pos=entry.getKey(); TrackRecord record=entry.getValue();
            for(Vec3d axis:axes(record.shape)) {
                Vec3d center=new Vec3d(pos.getX()+.5,pos.getY()+(record.shape.slope()?.5:0),pos.getZ()+.5);
                Node a=Node.at(center.subtract(axis.scale(.5))),b=Node.at(center.add(axis.scale(.5)));
                // Every centre is a graph node so a signal or observer can occupy it.
                Node middle=Node.at(center);
                add(a,middle,a.position().distanceTo(middle.position()),pos,null);
                add(middle,b,middle.position().distanceTo(b.position()),pos,null);
            }
            for(TrackCurve curve:record.curves) {
                if(!curve.primary(pos) || !tracks.containsKey(curve.second))continue;
                Node a=Node.at(curve.start),b=Node.at(curve.finish);
                if(!a.equals(b))add(a,b,curve.length(),pos,curve);
            }
        }
        rebuild=false;
    }
    private void add(Node a,Node b,double length,BlockPos pos,@Nullable TrackCurve curve){
        Travel forward=new Travel(a,b,length,pos,curve,false,dimension());
        graph.computeIfAbsent(a,k->new ArrayList<>()).add(forward);
        graph.computeIfAbsent(b,k->new ArrayList<>()).add(new Travel(b,a,length,pos,curve,true,dimension()));
        Vec3d p=a.position(),q=b.position();
        double minX=Math.min(p.x,q.x),maxX=Math.max(p.x,q.x),minZ=Math.min(p.z,q.z),maxZ=Math.max(p.z,q.z);
        if(curve!=null)for(Vec3d control:new Vec3d[]{curve.control1,curve.control2}) {
            minX=Math.min(minX,control.x);maxX=Math.max(maxX,control.x);
            minZ=Math.min(minZ,control.z);maxZ=Math.max(maxZ,control.z);
        }
        for(int x=(int)Math.floor(minX/16D);x<=(int)Math.floor(maxX/16D);x++)
            for(int z=(int)Math.floor(minZ/16D);z<=(int)Math.floor(maxZ/16D);z++)
                spatialEdges.computeIfAbsent(ChunkPos.asLong(x,z),k->new ArrayList<>()).add(forward);
    }
    private static List<Vec3d> axes(TrackShape shape) {
        Vec3d second;
        switch (shape) {
            case CR_O:
                second = new Vec3d(1,0,0);
                break;
            case CR_D:
                second = new Vec3d(-1,0,1);
                break;
            case CR_PDX:
            case CR_PDZ:
                second = new Vec3d(1,0,1);
                break;
            case CR_NDX:
            case CR_NDZ:
                second = new Vec3d(-1,0,1);
                break;
            default:
                second = null;
                break;
        }
        return second==null?Collections.singletonList(shape.axis()):Arrays.asList(shape.axis(),second);
    }
    /** Shortest route across straight segments, junctions and saved curves. */
    public List<Travel> route(Node source,Node destination) {
        return route(source,destination,null,null);
    }
    /** Station routing retains entry direction so a longer valid approach can beat a wrong-side shortcut. */
    List<Travel> route(Node source,Node destination,@Nullable Travel incoming,@Nullable Target station) {
        ensureGraph();
        if(source.equals(destination)&&(station==null||incoming!=null&&stationApproach(station,incoming)))return Collections.emptyList();
        final class State {
            private final Node node;
            private final Travel incoming;

            State(Node node, Travel incoming) {
                this.node = node;
                this.incoming = incoming;
            }

            public Node node() { return node; }
            public Travel incoming() { return incoming; }

            @Override
            public boolean equals(Object obj) {
                if (this == obj) return true;
                if (!(obj instanceof State)) return false;
                State other = (State) obj;
                return Objects.equals(node, other.node)
                        && Objects.equals(incoming, other.incoming);
            }

            @Override
            public int hashCode() {
                int result = Objects.hashCode(node);
                return 31 * result + Objects.hashCode(incoming);
            }

            @Override
            public String toString() {
                return "State[node=" + node + ", incoming=" + incoming + "]";
            }
        }
        final class Previous {
            private final State state;
            private final Travel edge;

            Previous(State state, Travel edge) {
                this.state = state;
                this.edge = edge;
            }

            public State state() { return state; }
            public Travel edge() { return edge; }

            @Override
            public boolean equals(Object obj) {
                if (this == obj) return true;
                if (!(obj instanceof Previous)) return false;
                Previous other = (Previous) obj;
                return Objects.equals(state, other.state)
                        && Objects.equals(edge, other.edge);
            }

            @Override
            public int hashCode() {
                int result = Objects.hashCode(state);
                return 31 * result + Objects.hashCode(edge);
            }

            @Override
            public String toString() {
                return "Previous[state=" + state + ", edge=" + edge + "]";
            }
        }
        Map<State,Double> distance=new HashMap<>();
        Map<State,Previous> previous=new HashMap<>();
        final class Candidate {
            private final State state;
            private final double distance;

            Candidate(State state, double distance) {
                this.state = state;
                this.distance = distance;
            }

            public State state() { return state; }
            public double distance() { return distance; }

            @Override
            public boolean equals(Object obj) {
                if (this == obj) return true;
                if (!(obj instanceof Candidate)) return false;
                Candidate other = (Candidate) obj;
                return Objects.equals(state, other.state)
                        && Double.compare(distance, other.distance) == 0;
            }

            @Override
            public int hashCode() {
                int result = Objects.hashCode(state);
                return 31 * result + Double.hashCode(distance);
            }

            @Override
            public String toString() {
                return "Candidate[state=" + state + ", distance=" + distance + "]";
            }
        }
        PriorityQueue<Candidate> queue=new PriorityQueue<>(Comparator.comparingDouble(Candidate::distance));
        State origin=new State(source,incoming),goal=null;
        distance.put(origin,0D);queue.add(new Candidate(origin,0D));
        int visited=0;
        while(!queue.isEmpty()&&visited++<MAX_TRACKS*8) {
            Candidate current=queue.poll();
            State state=current.state;
            if(current.distance>distance.getOrDefault(state,Double.POSITIVE_INFINITY))continue;
            if(state.node.equals(destination)&&(station==null||state.incoming!=null&&stationApproach(station,state.incoming))){goal=state;break;}
            for(Travel edge:graph.getOrDefault(state.node,Collections.emptyList())) {
                if(state.incoming!=null) {
                    if(edge.to.equals(state.incoming.from)&&edge.track.equals(state.incoming.track))continue;
                    if(!permitsTransition(state.incoming.track,state.node,state.incoming.tangent(1D),edge))continue;
                }
                double next=current.distance+edge.length;
                State nextState=new State(edge.to,edge);
                if(next>=distance.getOrDefault(nextState,Double.POSITIVE_INFINITY))continue;
                distance.put(nextState,next);previous.put(nextState,new Previous(state,edge));queue.add(new Candidate(nextState,next));
            }
        }
        if(goal==null)return Collections.emptyList();
        List<Travel> result=new ArrayList<>();State cursor=goal;
        while(!cursor.equals(origin)){
            Previous step=previous.get(cursor);if(step==null)return Collections.emptyList();
            result.add(step.edge);cursor=step.state;
        }
        Collections.reverse(result);return result;
    }
    @Override public void readFromNBT(NBTTagCompound root) {
        tracks.clear();targets.clear();sections.clear();signalBoundaries.clear();signalIndexDirty=true;occupied.clear();occupationTrain.clear();NBTTagList list=root.getTagList("Tracks",10);
        for(int i=0;i<list.tagCount()&&i<MAX_TRACKS;i++){
            NBTTagCompound tag=list.getCompoundTagAt(i);BlockPos pos=BlockPos.fromLong(tag.getLong("Pos"));
            TrackShape shape=TrackShape.byMeta(tag.getInteger("Shape"));NBTTagList links=tag.getTagList("Curves",10);
            List<TrackCurve> curves=new ArrayList<>();
            for(int j=0;j<links.tagCount()&&j<64;j++){
                TrackCurve curve=TrackCurve.read(links.getCompoundTagAt(j));
                if(curve.first.equals(pos)||curve.second.equals(pos))curves.add(curve);
            }
            tracks.put(pos,new TrackRecord(shape,curves));
        }
        NBTTagList points=root.getTagList("Targets",10);
        for(int i=0;i<points.tagCount()&&i<MAX_TRACKS;i++) {
            NBTTagCompound tag=points.getCompoundTagAt(i);
            String kind=tag.getString("Kind");
            if(!kind.equals("station")&&!kind.equals("signal")&&!kind.equals("observer"))continue;
            BlockPos owner=BlockPos.fromLong(tag.getLong("Owner"));
            targets.put(owner,new Target(owner,BlockPos.fromLong(tag.getLong("Track")),kind,
                    tag.getBoolean("Front"),tag.getString("Name")));
        }
        NBTTagList trains=root.getTagList("Occupation",10);
        for(int i=0;i<trains.tagCount()&&i<MAX_TRACKS;i++) {
            NBTTagCompound tag=trains.getCompoundTagAt(i);
            if(!tag.hasUniqueId("Train"))continue;
            Set<EdgeKey> edges=new HashSet<>();NBTTagList saved=tag.getTagList("Edges",10);
            for(int j=0;j<saved.tagCount()&&j<4096;j++) {
                NBTTagCompound edge=saved.getCompoundTagAt(j);
                Node a=new Node(edge.getInteger("AX"),edge.getInteger("AY"),edge.getInteger("AZ"));
                Node b=new Node(edge.getInteger("BX"),edge.getInteger("BY"),edge.getInteger("BZ"));
                edges.add(new EdgeKey(a,b,BlockPos.fromLong(edge.getLong("Owner"))));
            }
            if(!edges.isEmpty()) {
                UUID id=tag.getUniqueId("Train");occupied.put(id,edges);
                occupationTrain.put(id,tag.hasUniqueId("TrainGroup")?tag.getUniqueId("TrainGroup"):id);
            }
        }
        rebuild=true;
    }
    @Override public NBTTagCompound writeToNBT(NBTTagCompound root) {
        NBTTagList list=new NBTTagList();
        for(Map.Entry<BlockPos,TrackRecord> entry:tracks.entrySet()){
            NBTTagCompound tag=new NBTTagCompound();tag.setLong("Pos",entry.getKey().toLong());
            tag.setInteger("Shape",entry.getValue().shape.ordinal());NBTTagList curves=new NBTTagList();
            for(TrackCurve curve:entry.getValue().curves)curves.appendTag(curve.write());
            tag.setTag("Curves",curves);list.appendTag(tag);
        }
        root.setTag("Tracks",list);
        NBTTagList points=new NBTTagList();
        for(Target target:targets.values()) {
            NBTTagCompound tag=new NBTTagCompound();tag.setLong("Owner",target.owner.toLong());
            tag.setLong("Track",target.track.toLong());tag.setString("Kind",target.kind);
            tag.setBoolean("Front",target.front);tag.setString("Name",target.name);points.appendTag(tag);
        }
        root.setTag("Targets",points);
        NBTTagList trains=new NBTTagList();
        for(Map.Entry<UUID,Set<EdgeKey>> entry:occupied.entrySet()) {
            NBTTagCompound tag=new NBTTagCompound();tag.setUniqueId("Train",entry.getKey());NBTTagList saved=new NBTTagList();
            tag.setUniqueId("TrainGroup",occupationTrain.getOrDefault(entry.getKey(),entry.getKey()));
            int count=0;
            for(EdgeKey edge:entry.getValue()) {
                if(count++>=4096)break;
                NBTTagCompound item=new NBTTagCompound();
                item.setInteger("AX",edge.first.x);item.setInteger("AY",edge.first.y);item.setInteger("AZ",edge.first.z);
                item.setInteger("BX",edge.second.x);item.setInteger("BY",edge.second.y);item.setInteger("BZ",edge.second.z);
                item.setLong("Owner",edge.owner.toLong());saved.appendTag(item);
            }
            tag.setTag("Edges",saved);trains.appendTag(tag);
        }
        root.setTag("Occupation",trains);return root;
    }
}
