package frc.robot.navigation;

import java.util.*;

import edu.wpi.first.wpilibj.smartdashboard.SmartDashboard;

/** Plans in meters, without moving the robot. Unknown cells are allowed in global planning. */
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
        return isSegmentFree(a,b,clearance);
    }
    public boolean isSegmentFree(Waypoint a, Waypoint b, double margin) {
        if (!map.isInsideWorld(a.x,a.y) || !map.isInsideWorld(b.x,b.y)) return false;
        double r=map.getResolutionMeters(), length=Math.hypot(b.x-a.x,b.y-a.y);
        int n=Math.max(1,(int)Math.ceil(length/(r/4)));
        double radius=margin+length/(2*n);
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
    // A single search: normal edges retain 25 cm; short endpoint links use 23 cm.
    private static final double END_MARGIN = 0.23, END_LINK = 0.40;
    public List<Waypoint> plan(double sx,double sy,double gx,double gy) {
        Waypoint start=new Waypoint(sx,sy), goal=new Waypoint(gx,gy);
        boolean sf=isSegmentFree(start,start), gf=isSegmentFree(goal,goal);
        SmartDashboard.putBoolean("ArenaMap/StartFree",sf);
        SmartDashboard.putBoolean("ArenaMap/GoalFree",gf);
        SmartDashboard.putBoolean("ArenaMap/PartialPath",false);
        if (!map.isInsideWorld(sx,sy)||!map.isInsideWorld(gx,gy)) return Collections.emptyList();
        if (isSegmentFree(start,goal)) return Collections.singletonList(goal);
        int w=map.getColumns(), h=map.getRows(), size=w*h;
        double[] g=new double[size]; Arrays.fill(g,Double.POSITIVE_INFINITY);
        int[] parent=new int[size]; Arrays.fill(parent,-1);
        PriorityQueue<Node> q=new PriorityQueue<>(Comparator.comparingDouble(n->n.f));
        for(int i=0;i<size;i++) {
            Waypoint p=center(i); double d=distance(start,p);
            if(d>END_LINK || !isSegmentFree(p,p) || !isSegmentFree(start,p,sf?clearance:END_MARGIN)) continue;
            g[i]=d; q.add(new Node(i,d+distance(p,goal),d));
        }
        int best=-1; double bestDist=Double.POSITIVE_INFINITY; boolean complete=false;
        while(!q.isEmpty()) {
            Node cur=q.poll(); if(cur.g>g[cur.id]) continue;
            Waypoint p=center(cur.id); double d=distance(p,goal);
            if(d<bestDist) { bestDist=d; best=cur.id; }
            if(d<=END_LINK && isSegmentFree(p,goal,gf?clearance:END_MARGIN)) {
                best=cur.id; complete=true; break;
            }
            int x=cur.id%w,y=cur.id/w;
            for(int dx=-1;dx<=1;dx++) for(int dy=-1;dy<=1;dy++) {
                int nx=x+dx,ny=y+dy;
                if((dx==0&&dy==0)||nx<0||ny<0||nx>=w||ny>=h) continue;
                int next=ny*w+nx; Waypoint np=center(next);
                double cost=cur.g+distance(p,np);
                if(cost>=g[next]||!isSegmentFree(p,np)) continue;
                g[next]=cost; parent[next]=cur.id; q.add(new Node(next,cost+distance(np,goal),cost));
            }
        }
        if(best<0) { SmartDashboard.putString("ArenaMap/Debug","Sem conexao inicial"); return Collections.emptyList(); }
        List<Waypoint> raw=new ArrayList<>();
        for(int p=best;p!=-1;p=parent[p]) raw.add(center(p));
        Collections.reverse(raw);
        List<Waypoint> result=new ArrayList<>(); Waypoint anchor=start;
        for(int i=0;i<raw.size();) {
            int j=raw.size()-1;
            while(j>i&&!isSegmentFree(anchor,raw.get(j))) j--;
            anchor=raw.get(j); result.add(anchor); i=j+1;
        }
        if(complete) result.add(goal);
        SmartDashboard.putBoolean("ArenaMap/PartialPath",!complete);
        SmartDashboard.putString("ArenaMap/Debug",complete?"Rota completa":"Rota parcial");
        return result;
    }
}
