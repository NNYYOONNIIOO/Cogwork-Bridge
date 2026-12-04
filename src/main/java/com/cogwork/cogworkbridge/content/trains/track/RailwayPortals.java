package com.cogwork.cogworkbridge.content.trains.track;

import com.google.common.collect.ImmutableList;
import net.minecraft.tileentity.TileEntity;
import java.util.Objects;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.PriorityQueue;
import net.minecraft.block.state.IBlockState;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldServer;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.block.BlockPortal;
import net.minecraft.init.Blocks;
import net.minecraft.entity.item.EntityMinecartEmpty;
import net.minecraft.nbt.*;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.*;
import net.minecraft.world.*;
import net.minecraft.world.storage.WorldSavedData;
import net.minecraftforge.common.DimensionManager;
import java.util.*;

/** Portal pairing and routes between dimension-local track graphs; no portal is generated automatically. */
public final class RailwayPortals extends WorldSavedData {
    private static final String NAME="cogworkbridge_railway_portals";
    private static boolean connecting;
    private static final class Link {
        private final BlockPos track;
        private final EnumFacing face;
        private final int dimension;
        private final BlockPos other;
        private final EnumFacing otherFace;

        private Link(BlockPos track, EnumFacing face, int dimension, BlockPos other, EnumFacing otherFace) {
            this.track = track;
            this.face = face;
            this.dimension = dimension;
            this.other = other;
            this.otherFace = otherFace;
        }

        public BlockPos track() { return track; }
        public EnumFacing face() { return face; }
        public int dimension() { return dimension; }
        public BlockPos other() { return other; }
        public EnumFacing otherFace() { return otherFace; }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) return true;
            if (!(obj instanceof Link)) return false;
            Link other = (Link) obj;
            return Objects.equals(track, other.track)
                    && Objects.equals(face, other.face)
                    && dimension == other.dimension
                    && Objects.equals(this.other, other.other)
                    && Objects.equals(otherFace, other.otherFace);
        }

        @Override
        public int hashCode() {
            int result = Objects.hashCode(track);
            result = 31 * result + Objects.hashCode(face);
            result = 31 * result + dimension;
            result = 31 * result + Objects.hashCode(other);
            return 31 * result + Objects.hashCode(otherFace);
        }

        @Override
        public String toString() {
            return "Link[track=" + track + ", face=" + face + ", dimension=" + dimension + ", other=" + other
                    + ", otherFace=" + otherFace + "]";
        }
    }
    /** Rigid portal frames. Directions point into the source and out of the destination. */
    public static final class Passage {
        private final int sourceDimension;
        private final int targetDimension;
        private final Vec3d source;
        private final Vec3d target;
        private final EnumFacing sourceDirection;
        private final EnumFacing targetDirection;

        public Passage(
            int sourceDimension,
            int targetDimension,
            Vec3d source,
            Vec3d target,
            EnumFacing sourceDirection,
            EnumFacing targetDirection) {
            this.sourceDimension = sourceDimension;
            this.targetDimension = targetDimension;
            this.source = source;
            this.target = target;
            this.sourceDirection = sourceDirection;
            this.targetDirection = targetDirection;
        }

        public int sourceDimension() { return sourceDimension; }
        public int targetDimension() { return targetDimension; }
        public Vec3d source() { return source; }
        public Vec3d target() { return target; }
        public EnumFacing sourceDirection() { return sourceDirection; }
        public EnumFacing targetDirection() { return targetDirection; }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) return true;
            if (!(obj instanceof Passage)) return false;
            Passage other = (Passage) obj;
            return sourceDimension == other.sourceDimension
                    && targetDimension == other.targetDimension
                    && Objects.equals(source, other.source)
                    && Objects.equals(target, other.target)
                    && Objects.equals(sourceDirection, other.sourceDirection)
                    && Objects.equals(targetDirection, other.targetDirection);
        }

        @Override
        public int hashCode() {
            int result = sourceDimension;
            result = 31 * result + targetDimension;
            result = 31 * result + Objects.hashCode(source);
            result = 31 * result + Objects.hashCode(target);
            result = 31 * result + Objects.hashCode(sourceDirection);
            return 31 * result + Objects.hashCode(targetDirection);
        }

        @Override
        public String toString() {
            return "Passage[sourceDimension=" + sourceDimension + ", targetDimension=" + targetDimension
                    + ", source=" + source + ", target=" + target + ", sourceDirection=" + sourceDirection
                    + ", targetDirection=" + targetDirection + "]";
        }

        public Vec3d mapVector(Vec3d vector) {
            Vec3d a=new Vec3d(sourceDirection.getDirectionVec()), b=new Vec3d(targetDirection.getDirectionVec());
            Vec3d rightA=new Vec3d(-a.z,0,a.x), rightB=new Vec3d(-b.z,0,b.x);
            return b.scale(vector.dotProduct(a)).add(rightB.scale(vector.dotProduct(rightA))).add(0,vector.y,0);
        }
        public Vec3d map(Vec3d point) { return target.add(mapVector(point.subtract(source))); }
        public Passage reverse() { return new Passage(targetDimension,sourceDimension,target,source,
                targetDirection.getOpposite(),sourceDirection.getOpposite()); }
        public double sourceDistance(Vec3d point) { return point.subtract(source).dotProduct(new Vec3d(sourceDirection.getDirectionVec())); }
        public NBTTagCompound write() {
            NBTTagCompound tag=new NBTTagCompound();tag.setInteger("FromDimension",sourceDimension);tag.setInteger("ToDimension",targetDimension);
            tag.setDouble("FromX",source.x);tag.setDouble("FromY",source.y);tag.setDouble("FromZ",source.z);
            tag.setDouble("ToX",target.x);tag.setDouble("ToY",target.y);tag.setDouble("ToZ",target.z);
            tag.setByte("FromDirection",(byte)sourceDirection.getIndex());tag.setByte("ToDirection",(byte)targetDirection.getIndex());return tag;
        }
        public static Passage read(NBTTagCompound tag) {
            if(!tag.hasKey("FromX")||!tag.hasKey("ToX"))return null;
            EnumFacing a=EnumFacing.byIndex(tag.getByte("FromDirection")), b=EnumFacing.byIndex(tag.getByte("ToDirection"));
            if(a.getAxis()==EnumFacing.Axis.Y||b.getAxis()==EnumFacing.Axis.Y)return null;
            Vec3d from=new Vec3d(tag.getDouble("FromX"),tag.getDouble("FromY"),tag.getDouble("FromZ"));
            Vec3d to=new Vec3d(tag.getDouble("ToX"),tag.getDouble("ToY"),tag.getDouble("ToZ"));
            if(!Double.isFinite(from.lengthSquared())||!Double.isFinite(to.lengthSquared()))return null;
            return new Passage(tag.getInteger("FromDimension"),tag.getInteger("ToDimension"),from,to,a,b);
        }
    }
    private final Map<BlockPos,Link> links=new LinkedHashMap<>();
    public RailwayPortals(){this(NAME);}
    public RailwayPortals(String name){super(name);}
    private static RailwayPortals get(World world) {
        MapStorage storage=world.getPerWorldStorage();RailwayPortals data=(RailwayPortals)storage.getOrLoadData(RailwayPortals.class,NAME);
        if(data==null){data=new RailwayPortals();storage.setData(NAME,data);}return data;
    }
    public static void remove(World world,BlockPos pos) {
        RailwayPortals data=get(world);
        Link old=data.links.remove(pos);
        setLinked(world,pos,false);
        if(old==null)return;
        data.markDirty();
        WorldServer other=DimensionManager.getWorld(old.dimension);
        if(other==null)return;
        RailwayPortals peer=get(other);
        Link reverse=peer.links.get(old.other);
        if(reverse!=null&&reverse.dimension==world.provider.getDimension()&&reverse.other.equals(pos)) {
            peer.links.remove(old.other);peer.markDirty();setLinked(other,old.other,false);
        }
    }
    private static void setLinked(World world,BlockPos pos,boolean linked){TileEntity tileCandidate;
    if(world.isBlockLoaded(pos)&&(tileCandidate = world.getTileEntity(pos)) instanceof TrackTileEntity){
        TrackTileEntity tile = (TrackTileEntity) tileCandidate;
        tile.setPortalLinked(linked);
    }}
    private static boolean valid(World world,Link link) {
        BlockPos portalPos=link.track.offset(link.face);
        if(!world.isBlockLoaded(link.track)||!world.isBlockLoaded(portalPos))return true;
        IBlockState state=world.getBlockState(link.track);IBlockState portal=world.getBlockState(portalPos);
        return state.getBlock() instanceof TrackBlock&&(state.getValue(TrackBlock.SHAPE)==TrackShape.XO&&link.face.getAxis()==EnumFacing.Axis.X
                ||state.getValue(TrackBlock.SHAPE)==TrackShape.ZO&&link.face.getAxis()==EnumFacing.Axis.Z)
                &&portal.getBlock()==Blocks.PORTAL&&portal.getValue(BlockPortal.AXIS)!=link.face.getAxis();
    }
    private static RailwayNetworkData.Node boundary(BlockPos pos,EnumFacing face) {
        return RailwayNetworkData.Node.at(new Vec3d(pos.getX()+.5+face.getXOffset()*.5,pos.getY(),pos.getZ()+.5+face.getZOffset()*.5));
    }
    /** A portal can start clipping the body before either bogey reaches its boundary. */
    static Passage nearby(World world,Vec3d position,Vec3d heading,double reach) {
        if(world.getMinecraftServer()==null||heading==null)return null;
        Passage best=null;double distance=Double.MAX_VALUE;
        for(Link link:get(world).links.values()) {
            if(!valid(world,link)||!world.isBlockLoaded(link.track))continue;
            Vec3d normal=new Vec3d(link.face.getDirectionVec()), at=boundary(link.track,link.face).position();
            Vec3d delta=position.subtract(at);
            if(Math.abs(heading.dotProduct(normal))<.95||Math.abs(delta.x*normal.z-delta.z*normal.x)>.25
                    ||Math.abs(delta.y)>1||delta.dotProduct(normal)>1||delta.lengthSquared()>reach*reach)continue;
            WorldServer target=world.getMinecraftServer().getWorld(link.dimension);
            Link peer=target==null?null:get(target).links.get(link.other);
            if(peer==null||!valid(target,peer)||!target.isBlockLoaded(link.other))continue;
            if(delta.lengthSquared()<distance) {
                distance=delta.lengthSquared();best=new Passage(world.provider.getDimension(),link.dimension,at,
                        boundary(link.other,link.otherFace).position(),link.face,link.otherFace.getOpposite());
            }
        }
        return best;
    }
    /** Periodic maintenance must not initialize dimensions or keep them loaded. */
    public static void discover(World world,BlockPos pos) {discover(world,pos,false);}
    static void discover(World world,BlockPos pos,boolean allowDimensionLoad) {
        if(world.isRemote||connecting||!(world instanceof WorldServer)||!world.isBlockLoaded(pos))return;
        WorldServer source = (WorldServer) world;
        Link linked=get(world).links.get(pos);
        if(linked!=null) {
            if(!valid(world,linked))remove(world,pos);
            else {
                setLinked(world,pos,true);
                WorldServer peer=DimensionManager.getWorld(linked.dimension);
                // An unloaded world or portal chunk is not a broken connection.
                if(peer==null||!peer.isBlockLoaded(linked.other)||!peer.isBlockLoaded(linked.other.offset(linked.otherFace)))return;
                Link reverse=get(peer).links.get(linked.other);
                if(reverse==null||reverse.dimension!=world.provider.getDimension()||!reverse.other.equals(pos)||!valid(peer,reverse))remove(world,pos);
                else {setLinked(peer,linked.other,true);return;}
            }
        }
        IBlockState state=world.getBlockState(pos);if(!(state.getBlock() instanceof TrackBlock))return;
        TrackShape shape=state.getValue(TrackBlock.SHAPE);if(shape!=TrackShape.XO&&shape!=TrackShape.ZO)return;
        int dim=world.provider.getDimension();if(dim!=0&&dim!=-1)return;
        for(EnumFacing face:EnumFacing.HORIZONTALS) {
            if(face.getAxis()!=(shape==TrackShape.XO?EnumFacing.Axis.X:EnumFacing.Axis.Z))continue;
            BlockPos portalPos=pos.offset(face);
            if(!world.isBlockLoaded(portalPos))continue;
            IBlockState portalState=world.getBlockState(portalPos);
            if(portalState.getBlock()!=Blocks.PORTAL||portalState.getValue(BlockPortal.AXIS)==face.getAxis())continue;
            connecting=true;
            try {
                int targetDimension=dim==0?-1:0;
                WorldServer other=DimensionManager.getWorld(targetDimension);
                // Only placement/portal changes may load a world to create a real link.
                if(other==null&&allowDimensionLoad)other=source.getMinecraftServer().getWorld(targetDimension);
                if(other==null)return;
                EntityMinecartEmpty probe=new EntityMinecartEmpty(world);
                probe.setLocationAndAngles(pos.getX()+.5,pos.getY(),pos.getZ()+.5,face.getHorizontalAngle(),0);
                probe.setPortal(portalPos);
                double factor=world.provider.getMovementFactor()/other.provider.getMovementFactor();
                probe.setWorld(other);probe.dimension=other.provider.getDimension();
                probe.setLocationAndAngles(MathHelper.clamp(probe.posX*factor,-29999872,29999872),probe.posY,
                        MathHelper.clamp(probe.posZ*factor,-29999872,29999872),probe.rotationYaw,0);
                if(!other.getDefaultTeleporter().placeInExistingPortal(probe,probe.rotationYaw))continue;
                BlockPos portal=null;double best=Double.MAX_VALUE;
                BlockPos around=new BlockPos(probe);
                for(BlockPos candidate:BlockPos.getAllInBox(around.add(-3,-3,-3),around.add(3,3,3)))
                    if(other.getBlockState(candidate).getBlock()==Blocks.PORTAL&&candidate.distanceSq(around)<best){portal=candidate.toImmutable();best=candidate.distanceSq(around);}
                if(portal==null)continue;
                while(other.getBlockState(portal.down()).getBlock()==Blocks.PORTAL)portal=portal.down();
                EnumFacing outward=EnumFacing.fromAngle(probe.rotationYaw);
                EnumFacing.Axis portalAxis=other.getBlockState(portal).getValue(BlockPortal.AXIS);
                if(outward.getAxis()==portalAxis)outward=portalAxis==EnumFacing.Axis.X?EnumFacing.NORTH:EnumFacing.EAST;
                BlockPos peer=portal.offset(outward);IBlockState existing=other.getBlockState(peer);
                TrackShape peerShape=outward.getAxis()==EnumFacing.Axis.X?TrackShape.XO:TrackShape.ZO;
                if(existing.getBlock() instanceof TrackBlock&&existing.getValue(TrackBlock.SHAPE)!=peerShape)continue;
                Link peerLink=get(other).links.get(peer);if(peerLink!=null&&(!peerLink.other.equals(pos)||peerLink.dimension!=dim))continue;
                if(!(existing.getBlock() instanceof TrackBlock)&&!existing.getBlock().isReplaceable(other,peer))continue;
                if(!(existing.getBlock() instanceof TrackBlock))other.setBlockState(peer,state.withProperty(TrackBlock.SHAPE,peerShape),3);
                get(world).links.put(pos.toImmutable(),new Link(pos.toImmutable(),face,other.provider.getDimension(),peer,outward.getOpposite()));
                get(other).links.put(peer,new Link(peer,outward.getOpposite(),dim,pos.toImmutable(),face));
                get(world).markDirty();get(other).markDirty();setLinked(world,pos,true);setLinked(other,peer,true);RailwayNetworkData.get(other).update(other,peer);return;
            } finally {connecting=false;}
        }
    }
    public static TrackCursor next(World world,BlockPos track,RailwayNetworkData.Node junction,Vec3d tangent) {
        Link link=get(world).links.get(track);if(link==null||!boundary(track,link.face).equals(junction)
                ||tangent.dotProduct(new Vec3d(link.face.getDirectionVec()))<.8||world.getMinecraftServer()==null)return null;
        WorldServer other=world.getMinecraftServer().getWorld(link.dimension);if(other==null||!valid(world,link))return null;
        Link peer=get(other).links.get(link.other);if(peer==null||!valid(other,peer)||!other.isBlockLoaded(link.other))return null;
        RailwayNetworkData graph=RailwayNetworkData.get(other);RailwayNetworkData.Node point=boundary(link.other,link.otherFace);
        for(RailwayNetworkData.Travel edge:graph.edges(point))if(edge.track().equals(link.other)&&TrackCursor.usable(other,edge)
                &&edge.tangent(0).dotProduct(new Vec3d(link.otherFace.getOpposite().getDirectionVec()))>.8)return TrackCursor.onEdge(edge,0);
        return null;
    }
    /** Dijkstra over local routes and paired portal boundaries, retaining each edge's dimension. */
    public static List<RailwayNetworkData.Travel> route(World world,int startDim,RailwayNetworkData.Node start,int endDim,RailwayNetworkData.Node end) {
        final class Point {
            private final int dimension;
            private final RailwayNetworkData.Node node;

            Point(int dimension, RailwayNetworkData.Node node) {
                this.dimension = dimension;
                this.node = node;
            }

            public int dimension() { return dimension; }
            public RailwayNetworkData.Node node() { return node; }

            @Override
            public boolean equals(Object obj) {
                if (this == obj) return true;
                if (!(obj instanceof Point)) return false;
                Point other = (Point) obj;
                return dimension == other.dimension
                        && Objects.equals(node, other.node);
            }

            @Override
            public int hashCode() {
                int result = dimension;
                return 31 * result + Objects.hashCode(node);
            }

            @Override
            public String toString() {
                return "Point[dimension=" + dimension + ", node=" + node + "]";
            }
        }
        final class Candidate {
            private final Point point;
            private final double distance;
            private final List<RailwayNetworkData.Travel> path;

            Candidate(Point point, double distance, List<RailwayNetworkData.Travel> path) {
                this.point = point;
                this.distance = distance;
                this.path = path;
            }

            public Point point() { return point; }
            public double distance() { return distance; }
            public List<RailwayNetworkData.Travel> path() { return path; }

            @Override
            public boolean equals(Object obj) {
                if (this == obj) return true;
                if (!(obj instanceof Candidate)) return false;
                Candidate other = (Candidate) obj;
                return Objects.equals(point, other.point)
                        && Double.compare(distance, other.distance) == 0
                        && Objects.equals(path, other.path);
            }

            @Override
            public int hashCode() {
                int result = Objects.hashCode(point);
                result = 31 * result + Double.hashCode(distance);
                return 31 * result + Objects.hashCode(path);
            }

            @Override
            public String toString() {
                return "Candidate[point=" + point + ", distance=" + distance + ", path=" + path + "]";
            }
        }
        MinecraftServer server=world.getMinecraftServer();if(server==null)return ImmutableList.of();
        PriorityQueue<Candidate> queue=new PriorityQueue<Candidate>(Comparator.comparingDouble(Candidate::distance));HashMap<Point, Double> seen=new HashMap<Point,Double>();
        queue.add(new Candidate(new Point(startDim,start),0,ImmutableList.of()));
        Candidate best=null;int visited=0;
        while(!queue.isEmpty()&&visited++<512) {
            Candidate c=queue.poll();if(c.distance>=seen.getOrDefault(c.point,Double.POSITIVE_INFINITY))continue;seen.put(c.point,c.distance);
            WorldServer level=server.getWorld(c.point.dimension);if(level==null)continue;RailwayNetworkData graph=RailwayNetworkData.get(level);
            if(c.point.dimension==endDim) {
                List<RailwayNetworkData.Travel> tail=graph.route(c.point.node,end);
                if(!tail.isEmpty()||c.point.node.equals(end)) {ArrayList<RailwayNetworkData.Travel> path=new ArrayList<>(c.path);path.addAll(tail);double cost=c.distance+tail.stream().mapToDouble(RailwayNetworkData.Travel::length).sum();if(best==null||cost<best.distance)best=new Candidate(new Point(endDim,end),cost,path);}
            }
            for(Link link:get(level).links.values()) {
                if(!valid(level,link))continue;
                RailwayNetworkData.Node at=boundary(link.track,link.face);List<RailwayNetworkData.Travel> segment=graph.route(c.point.node,at);
                if(segment.isEmpty()&&!c.point.node.equals(at))continue;
                ArrayList<RailwayNetworkData.Travel> path=new ArrayList<>(c.path);path.addAll(segment);double cost=c.distance+segment.stream().mapToDouble(RailwayNetworkData.Travel::length).sum();
                if(best==null||cost<best.distance)queue.add(new Candidate(new Point(link.dimension,boundary(link.other,link.otherFace)),cost+.001,path));
            }
        }return best==null?ImmutableList.of():best.path;
    }
    @Override public void readFromNBT(NBTTagCompound root) {
        links.clear();NBTTagList list=root.getTagList("Links",10);for(int i=0;i<Math.min(100000,list.tagCount());i++) {
            NBTTagCompound t=list.getCompoundTagAt(i);BlockPos pos=BlockPos.fromLong(t.getLong("Pos"));
            links.put(pos,new Link(pos,EnumFacing.byIndex(t.getInteger("Face")),t.getInteger("Dimension"),BlockPos.fromLong(t.getLong("Other")),EnumFacing.byIndex(t.getInteger("OtherFace"))));
        }
    }
    @Override public NBTTagCompound writeToNBT(NBTTagCompound root) {
        NBTTagList list=new NBTTagList();for(Link link:links.values()){NBTTagCompound t=new NBTTagCompound();t.setLong("Pos",link.track.toLong());t.setInteger("Face",link.face.getIndex());t.setInteger("Dimension",link.dimension);t.setLong("Other",link.other.toLong());t.setInteger("OtherFace",link.otherFace.getIndex());list.appendTag(t);}root.setTag("Links",list);return root;
    }
}
