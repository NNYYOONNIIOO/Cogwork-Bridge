package com.cogwork.cogworkbridge.content.trains.track;

import com.google.common.collect.ImmutableList;
import net.minecraft.tileentity.TileEntity;
import java.util.Objects;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** A bounded look-ahead along the driver's selected route, never a dimension/chunk load. */
final class TrainStationNavigation {
    static final class Approach {
        private final RailwayNetworkData.Target station;
        private final RailwayNetworkData.Node arrival;
        private final int direction;
        private final double distance;
        private final List<RailwayNetworkData.Travel> route;

        Approach(
            RailwayNetworkData.Target station,
            RailwayNetworkData.Node arrival,
            int direction,
            double distance,
            List<RailwayNetworkData.Travel> route) {
            this.station = station;
            this.arrival = arrival;
            this.direction = direction;
            this.distance = distance;
            this.route = route;
        }

        public RailwayNetworkData.Target station() { return station; }
        public RailwayNetworkData.Node arrival() { return arrival; }
        public int direction() { return direction; }
        public double distance() { return distance; }
        public List<RailwayNetworkData.Travel> route() { return route; }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) return true;
            if (!(obj instanceof Approach)) return false;
            Approach other = (Approach) obj;
            return Objects.equals(station, other.station)
                    && Objects.equals(arrival, other.arrival)
                    && direction == other.direction
                    && Double.compare(distance, other.distance) == 0
                    && Objects.equals(route, other.route);
        }

        @Override
        public int hashCode() {
            int result = Objects.hashCode(station);
            result = 31 * result + Objects.hashCode(arrival);
            result = 31 * result + direction;
            result = 31 * result + Double.hashCode(distance);
            return 31 * result + Objects.hashCode(route);
        }

        @Override
        public String toString() {
            return "Approach[station=" + station + ", arrival=" + arrival + ", direction=" + direction
                    + ", distance=" + distance + ", route=" + route + "]";
        }
    }
    private TrainStationNavigation() { }

    @Nullable static RailwayTargetTile.Station parkedAt(World world,RailwayCarriageEntity train) {
        for(RailwayNetworkData.Target target:RailwayNetworkData.get(world).targets()) {
            TileEntity stationCandidate;
            if(target.kind().equals("station")&&world.isBlockLoaded(target.owner())
                    &&(stationCandidate = world.getTileEntity(target.owner())) instanceof RailwayTargetTile.Station
                    &&!((RailwayTargetTile.Station) stationCandidate).assembling()&&((RailwayTargetTile.Station) stationCandidate).stoppedTrain()==train){
                        RailwayTargetTile.Station station = (RailwayTargetTile.Station) stationCandidate;
                        return station;
                    }
        }
        return null;
    }

    @Nullable static Approach find(World world,RailwayNetworkData graph,TrackCursor leading,int direction,
                                   int steering,double speed,UUID train) {
        RailwayNetworkData.Travel edge=leading.edge(graph);
        if(edge==null||edge.dimension()!=world.provider.getDimension())return null;
        double stopping=speed*speed/(2D*.0075D),minimum=.75D*stopping,maximum=Math.max(32D,1.5D*stopping);
        Map<RailwayNetworkData.Node,List<RailwayNetworkData.Target>> stations=new HashMap<>();
        for(RailwayNetworkData.Target station:graph.targets()) {
            TileEntity tileCandidate;
            if(!station.kind().equals("station")||!world.isBlockLoaded(station.owner())
                    ||!((tileCandidate = world.getTileEntity(station.owner())) instanceof RailwayTargetTile.Station)
                    ||((RailwayTargetTile.Station) tileCandidate).assembling()||!((RailwayTargetTile.Station) tileCandidate).hasValidTarget())continue;
            RailwayNetworkData.Node arrival=graph.stationArrival(station);
            if(arrival!=null)stations.computeIfAbsent(arrival,key->new ArrayList<>()).add(station);
        }
        if(stations.isEmpty())return null;
        double distance=edge.length()*(direction>0?1D-leading.progress():leading.progress());
        if(direction<0)edge=reverse(edge);
        List<RailwayNetworkData.Travel> route=new ArrayList<>();
        for(int steps=0;steps<1024&&distance<=maximum;steps++) {
            if(!TrackCursor.usable(world,edge))return null;
            for(RailwayNetworkData.Target station:stations.getOrDefault(edge.to(),ImmutableList.of())) {
                if(distance<minimum||!graph.stationApproach(station,edge))continue;
                RailwayTargetTile.Station tile=(RailwayTargetTile.Station)world.getTileEntity(station.owner());
                RailwayCarriageEntity present=tile.stoppedTrain();
                if(present==null||present.trainId().equals(train))
                    return new Approach(station,edge.to(),direction,distance,new ArrayList<>(route));
            }
            Vec3d tangent=edge.tangent(1D).normalize();
            RailwayNetworkData.Travel next=TrackCursor.choose(world,graph,edge.to(),edge.from(),edge.track(),tangent,steering);
            if(next==null||next.dimension()!=graph.dimension())return null;
            route.add(next);distance+=next.length();edge=next;
        }
        return null;
    }

    static RailwayNetworkData.Travel reverse(RailwayNetworkData.Travel edge) {
        return new RailwayNetworkData.Travel(edge.to(),edge.from(),edge.length(),edge.track(),edge.curve(),
                !edge.reversed(),edge.dimension());
    }
}
