package frc.robot.navigation;

import java.util.*;

import edu.wpi.first.wpilibj.smartdashboard.SmartDashboard;

/** Plans in meters, without moving the robot. Unknown cells are blocked. */
public final class AStarPathPlanner {
    public static final class Waypoint {
        public final double x, y;
        public Waypoint(double x, double y) { this.x=x; this.y=y; }
        @Override public String toString() { return String.format(Locale.US,"(%.3f, %.3f)",x,y); }
    }
    private final ArenaMap map;
    private final double clearance;
    public AStarPathPlanner(ArenaMap map, double clearanceMeters) {
        if (!Double.isFinite(clearanceMeters) || clearanceMeters < 0) throw new IllegalArgumentException("clearance");
        this.map=Objects.requireNonNull(map); this.clearance=clearanceMeters;
    }
    // Conservative swept disk: sample every quarter cell and add half a sample
    // to the radius. Test distance to the actual square, not its center.
    public boolean isSegmentFree(Waypoint a, Waypoint b) {
        if (!map.isInsideWorld(a.x,a.y) || !map.isInsideWorld(b.x,b.y)) return false;
        double r=map.getResolutionMeters(), length=Math.hypot(b.x-a.x,b.y-a.y);
        int n=Math.max(1,(int)Math.ceil(length/(r/4)));
        double radius=clearance+length/(2*n);
        for(int i=0;i<=n;i++) {
            double t=(double)i/n, x=a.x+t*(b.x-a.x), y=a.y+t*(b.y-a.y);
            for(int cx=map.worldToCellX(x-radius);cx<=map.worldToCellX(x+radius);cx++)
                for(int cy=map.worldToCellY(y-radius);cy<=map.worldToCellY(y+radius);cy++) {
                    double dx=Math.max(0,Math.abs(x-map.cellCenterX(cx))-r/2);
                    double dy=Math.max(0,Math.abs(y-map.cellCenterY(cy))-r/2);
                    if (Math.hypot(dx, dy) <= radius) {

                        if (cx < 0 || cx >= map.getColumns() ||
                            cy < 0 || cy >= map.getRows()) {
                            return false;
                        }
                    
                        if (map.isOccupied(cx, cy)) {
                            return false;
                        }
                    }
                }
        }
        return true;
    }
    private Waypoint center(int id) { return new Waypoint(map.cellCenterX(id%map.getColumns()),map.cellCenterY(id/map.getColumns())); }
    private static double distance(Waypoint a,Waypoint b) { return Math.hypot(a.x-b.x,a.y-b.y); }
    private static final class Node { final int id; final double f,g; Node(int id,double f,double g){this.id=id;this.f=f;this.g=g;} }
    /** Empty list means no verified route. Returned points exclude start. */
    public List<Waypoint> plan(double sx,double sy,double gx,double gy) 
    {
        Waypoint start=new Waypoint(sx,sy), goal=new Waypoint(gx,gy);

        boolean startFree = isSegmentFree(start, start);
        boolean goalFree = isSegmentFree(goal, goal);

        SmartDashboard.putBoolean(
            "ArenaMap/StartFree", startFree
        );

        SmartDashboard.putBoolean(
            "ArenaMap/GoalFree", goalFree
        );

        if (!startFree) {
            SmartDashboard.putString(
                "ArenaMap/Debug", "Inicio bloqueado"
            );

            return Collections.emptyList();
        }

        if (!goalFree) {
            SmartDashboard.putString(
                "ArenaMap/Debug", "Destino bloqueado"
            );

            return Collections.emptyList();
        }

        SmartDashboard.putString(
            "ArenaMap/Debug", "Inicio e destino validos"
        );
    
        if(isSegmentFree(start,goal)) return Collections.singletonList(goal);
        int w=map.getColumns(),h=map.getRows(),size=w*h;
        int s=map.worldToCellY(sy)*w+map.worldToCellX(sx), e=map.worldToCellY(gy)*w+map.worldToCellX(gx);

        if(!isSegmentFree(start,center(s))||!isSegmentFree(center(e),goal)) return Collections.emptyList();
        double[] g=new double[size]; Arrays.fill(g,Double.POSITIVE_INFINITY);
        int[] parent=new int[size]; Arrays.fill(parent,-1);
        PriorityQueue<Node> q=new PriorityQueue<>(Comparator.comparingDouble(n->n.f));
        g[s]=0; q.add(new Node(s,distance(center(s),center(e)),0));
        while(!q.isEmpty()) {
            Node cur=q.poll(); if(cur.g>g[cur.id]) continue;
            if(cur.id==e) {
                List<Waypoint> raw=new ArrayList<>();
                for(int p=e;p!=-1;p=parent[p]) raw.add(center(p));
                Collections.reverse(raw); raw.add(goal);
                List<Waypoint> result=new ArrayList<>(); Waypoint anchor=start;
                for(int i=0;i<raw.size();) {
                    int j=raw.size()-1; while(j>i&&!isSegmentFree(anchor,raw.get(j))) j--;
                    if(!isSegmentFree(anchor,raw.get(j))) return Collections.emptyList();
                    anchor=raw.get(j); result.add(anchor); i=j+1;
                }
                return result;
            }
            int x=cur.id%w,y=cur.id/w;
            for(int dx=-1;dx<=1;dx++) for(int dy=-1;dy<=1;dy++) {
                int nx=x+dx,ny=y+dy;
                if((dx==0&&dy==0)||nx<0||ny<0||nx>=w||ny>=h) continue;
                int next=ny*w+nx; double cost=cur.g+distance(center(cur.id),center(next));
                if(cost>=g[next]||!isSegmentFree(center(cur.id),center(next))) continue;
                g[next]=cost; parent[next]=cur.id; q.add(new Node(next,cost+distance(center(next),center(e)),cost));
            }
        }
        return Collections.emptyList();
    }
}
