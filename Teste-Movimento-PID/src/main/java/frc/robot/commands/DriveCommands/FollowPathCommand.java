package frc.robot.commands.DriveCommands;

import java.util.List;
import edu.wpi.first.wpilibj.Timer;
import edu.wpi.first.wpilibj.geometry.Pose2d;
import edu.wpi.first.wpilibj.geometry.Translation2d;
import edu.wpi.first.wpilibj.geometry.Rotation2d;
import edu.wpi.first.wpilibj.smartdashboard.SmartDashboard;
import edu.wpi.first.wpilibj2.command.CommandBase;
import frc.robot.Constants.ArenaConstants;
import frc.robot.Constants.AutoConstants;
import frc.robot.Constants.LidarConstants;
import frc.robot.navigation.ArenaMap;
import frc.robot.navigation.AStarPathPlanner;
import frc.robot.navigation.AStarPathPlanner.Waypoint;
import frc.robot.subsystems.LidarSubsystem;
import frc.robot.subsystems.OmnidriveSubsystem;

/** Experimental follower. Motion requires explicit opt-in and known-free local corridor. */
public class FollowPathCommand extends CommandBase {
    private final OmnidriveSubsystem drive;
    private final LidarSubsystem lidar;
    private final ArenaMap map;
    private final Translation2d target;
    private final AStarPathPlanner planner;
    private static final double LOCAL_CLEARANCE = 0.20;
    private static final double LOCAL_SPEED = 0.12;
    private static final double MAP_REPULSION_DISTANCE = 0.255;
    private static final double MAP_REPULSION_GAIN = 0.8;
    private static final double MAP_UPDATE_PERIOD = 0.10;
    private static final double DASHBOARD_PERIOD = 0.20;
    private static final double MAX_CONTROL_GAP = 0.10;
    private double nextMapUpdate, nextDashboard, nextSegmentCheck, lastCycle;
    private int validRays;
    private final double[] sectorRanges = new double[24];
    private Waypoint progressAnchor;
    private double progressTime;
    private int preferredSide = 1;
    private final double clearance;
    private final boolean allowMotion;
    private final Timer timer = new Timer();
    private List<Waypoint> path;
    private int index;
    private boolean finished, reached;
    private double nextPlan;
    private static final double LOOKAHEAD = 0.05;
    private static final double MAX_SPEED = 0.50;
    private static final double INTERMEDIATE_TOLERANCE = 0.05;
    private static final double DECEL_DISTANCE = 0.24;
    private static final double REPULSION_DISTANCE = 0.255;
    private static final double REPULSION_GAIN = 0.80;
    private static final double MAX_REPULSION = 0.60;
    private static final double HEADING_KP = -0.010;
    private static final double HEADING_MAX_OUTPUT = 0.40;
    private static final double HEADING_TOLERANCE = 0.5;

    private Rotation2d targetHeading;

    public FollowPathCommand(OmnidriveSubsystem drive, LidarSubsystem lidar,
            ArenaMap map, Translation2d target, double clearance, boolean allowMotion) {
        this.drive=drive; 
        this.lidar=lidar; 
        this.map=map; 
        this.target=target;
        this.clearance=Math.max(0.20 ,clearance); 
        this.allowMotion=allowMotion;
        planner= new AStarPathPlanner(map, this.clearance);
        addRequirements(drive, lidar);
    }
    @Override public void initialize() {
        drive.stop(); 
        targetHeading = Rotation2d.fromDegrees(ArenaConstants.kStartHeadingDegrees);
        lidar.startScan(); 
        path=null; 
        index=0; 
        finished=false; 
        progressAnchor=null; progressTime=0; preferredSide=1;
        //SmartDashboard.putBoolean("ArenaMap/RestrictedMode",false);
        reached=false; 
        nextPlan=2.0;
        nextMapUpdate=nextDashboard=nextSegmentCheck=lastCycle=0;
        validRays=0;
        timer.reset(); 
        timer.start(); 
        status("Mapeando");
        SmartDashboard.putNumberArray("ArenaMap/PathX",new double[0]);
        SmartDashboard.putNumberArray("ArenaMap/PathY",new double[0]);
        SmartDashboard.putNumber("ArenaMap/TargetX",target.getX());
        SmartDashboard.putNumber("ArenaMap/TargetY",target.getY());
    }
    private void status(String s) 
    { 
        SmartDashboard.putString("ArenaMap/PathStatus",s); 
    }
    private void publishMap(Pose2d p) {
        SmartDashboard.putNumber("ArenaMap/RobotX",p.getTranslation().getX());
        SmartDashboard.putNumber("ArenaMap/RobotY",p.getTranslation().getY());
        SmartDashboard.putString("ArenaMap/Grid",map.toAsciiString());
    }
    private void publishPath(Waypoint start) {
        double[] x=new double[path.size()+1], y=new double[x.length];
        x[0]=start.x; 
        y[0]=start.y;
        for(int i=0;i<path.size();i++)
        {
            x[i+1]=path.get(i).x;
            y[i+1]=path.get(i).y;
        }
        SmartDashboard.putNumberArray("ArenaMap/PathX",x);
        SmartDashboard.putNumberArray("ArenaMap/PathY",y);
    }
    // Conservative live LiDAR check of the swept circular footprint.
    // Each sector uses its minimum range and the worst angle in that sector.
    private boolean safeVelocity(Waypoint here, Translation2d velocity, Pose2d pose) {
        double norm = velocity.getNorm();
        if (!Double.isFinite(norm) || norm < 1e-6) return false;
        Translation2d unit = velocity.times(1.0 / norm);
        double length = LOOKAHEAD;
        double x = here.x + unit.getX()*length, y = here.y + unit.getY()*length;
        Waypoint ahead = new Waypoint(x, y);

        if (!planner.isSegmentFree(
            here, ahead, LOCAL_CLEARANCE)) {
            return false;
        }
        if (!map.isInsideWorld(here.x-LOCAL_CLEARANCE, here.y-LOCAL_CLEARANCE)
                || !map.isInsideWorld(here.x+LOCAL_CLEARANCE, here.y+LOCAL_CLEARANCE)
                || !map.isInsideWorld(x-LOCAL_CLEARANCE, y-LOCAL_CLEARANCE)
                || !map.isInsideWorld(x+LOCAL_CLEARANCE, y+LOCAL_CLEARANCE)) return false;
        Translation2d robotDir = unit.rotateBy(new Rotation2d().minus(pose.getRotation()));
        double angle = LidarConstants.kAnglePlusXDegrees + (LidarConstants.kYFollowsX?1:-1)
                * Math.toDegrees(Math.atan2(robotDir.getY(), robotDir.getX()));
        for (int i=0; i<360; i+=15) {
            double delta = Math.abs(Math.IEEEremainder(i-angle,360));
            double c = Math.cos(Math.toRadians(Math.max(0,delta-8)));
            // Upper bound on radial extent of the swept disk in this sector.
            double required = LOCAL_CLEARANCE + length*Math.max(0,c);
            if (!Double.isFinite(sectorRanges[i/15]) || sectorRanges[i/15] <= required) return false;
        }
        return true;
    }

    // Repulsao em coordenadas do campo. Uma contribuicao maxima por setor
    // evita que uma parede longa ganhe forca apenas por ter mais celulas.
    private Translation2d mapRepulsion(Waypoint here) {
        double range = MAP_REPULSION_DISTANCE;
        double half = map.getResolutionMeters()/2.0;
        double[] weights = new double[24];
        double[] vx = new double[24], vy = new double[24];
        double nearest = range;
        for (int cx=map.worldToCellX(here.x-range); cx<=map.worldToCellX(here.x+range); cx++) {
            for (int cy=map.worldToCellY(here.y-range); cy<=map.worldToCellY(here.y+range); cy++) {
                if (!map.isOccupied(cx,cy)) continue;
                double mx=map.cellCenterX(cx), my=map.cellCenterY(cy);
                double px=Math.max(mx-half,Math.min(mx+half,here.x));
                double py=Math.max(my-half,Math.min(my+half,here.y));
                double dx=here.x-px, dy=here.y-py;
                double d=Math.hypot(dx,dy);
                nearest=Math.min(nearest,d);
                if (d>=range || d<1e-9) continue; // sobreposicao: protecao local bloqueia
                double w=Math.min(1.0,(range-d)/(range-LOCAL_CLEARANCE));
                int k=(int)Math.floor((Math.atan2(dy,dx)+Math.PI)/(2*Math.PI)*24)%24;
                if(w>weights[k]) { weights[k]=w; vx[k]=w*dx/d; vy[k]=w*dy/d; }
            }
        }
        double x=0,y=0;
        for(int k=0;k<24;k++){ x+=vx[k]; y+=vy[k]; }
        double norm=Math.hypot(x,y);
        if(norm>1.0){ x/=norm; y/=norm; }
        SmartDashboard.putNumber("ArenaMap/MapNearestCapped",nearest);
        SmartDashboard.putNumber("ArenaMap/MapRepulsionX",x);
        SmartDashboard.putNumber("ArenaMap/MapRepulsionY",y);
        return new Translation2d(x,y);
    }

    private Translation2d corrected(Translation2d direction, double speed, Translation2d repulsion) {
        Translation2d push = repulsion.times(REPULSION_GAIN*speed);
        double n = push.getNorm();
        if (n > MAX_REPULSION) push = push.times(MAX_REPULSION/n);
        Translation2d v = direction.times(speed).plus(push);
        n = v.getNorm();
        return n > speed ? v.times(speed/n) : v;
    }

    @Override public void execute() {
        Pose2d pose = drive.getPose();
        double now = timer.get();
        if (now > AutoConstants.kWaypointTimeoutSeconds) { fail("Tempo limite"); return; }
        double gap=now-lastCycle;
        lastCycle=now;
        SmartDashboard.putNumber("ArenaMap/ControlGapMs",gap*1000.0);
        if(gap>MAX_CONTROL_GAP) { drive.stop(); }
        if(now>=nextMapUpdate) {
            nextMapUpdate=now+MAP_UPDATE_PERIOD;
            validRays=lidar.updateArenaMap(map,pose);
        }
        if(now>=nextDashboard) {
            nextDashboard=now+DASHBOARD_PERIOD;
            publishMap(pose);
        }
        if(gap>MAX_CONTROL_GAP) { status("Ciclo atrasado - parado"); return; }
        if (validRays < 180) { drive.stop(); status("LiDAR insuficiente"); return; }
        Waypoint here = new Waypoint(pose.getTranslation().getX(),pose.getTranslation().getY());
        if (now < 2.0) { drive.stop(); return; }
        double goalDistance = Math.hypot(target.getX()-here.x,target.getY()-here.y);
        if (!Double.isFinite(goalDistance)) { fail("Pose invalida"); return; }
        if (allowMotion && goalDistance <= AutoConstants.kPositionTolerance) {
            drive.stop(); reached=true; finished=true; status("Destino alcancado"); return;
        }
        if (path != null && !path.isEmpty() && now>=nextSegmentCheck) {
            nextSegmentCheck=now+MAP_UPDATE_PERIOD;
            Waypoint wp = path.get(index);
            double segmentDistance = Math.hypot(wp.x-here.x,wp.y-here.y);
            boolean endpoint = index==0 || (index==path.size()-1 && Math.hypot(wp.x-target.getX(),wp.y-target.getY())<1e-6);
            if (!planner.isSegmentFree(here,wp) && !(endpoint && segmentDistance<=0.30 && planner.isSegmentFree(here,wp,LOCAL_CLEARANCE))) path=null;
            else if(index==path.size()-1 && segmentDistance<=INTERMEDIATE_TOLERANCE && Math.hypot(wp.x-target.getX(),wp.y-target.getY())>1e-6) {
                path=null; nextPlan=now+0.5;
            }
        }
        if ((!allowMotion || path==null || path.isEmpty()) && now>=nextPlan) {
            drive.stop();
            double planStart=timer.get();
            path=planner.plan(here.x,here.y,target.getX(),target.getY());
            index=0; publishPath(here);
            nextPlan=timer.get()+0.5;
            SmartDashboard.putNumber("ArenaMap/PlanningTimeMs",(timer.get()-planStart)*1000.0);
            progressAnchor=null;
            return;
        }
        boolean local = path==null || path.isEmpty();
        if (!local && index==path.size()-1 && Math.hypot(path.get(index).x-target.getX(),path.get(index).y-target.getY())>1e-6 && Math.hypot(path.get(index).x-here.x,path.get(index).y-here.y)<=INTERMEDIATE_TOLERANCE) { path=null; local=true; }
        SmartDashboard.putBoolean("ArenaMap/LocalPursuit",local);
        if (!allowMotion) { drive.stop(); status(local?"Sem rota - teste parado":"Rota encontrada - teste parado"); return; }
        Waypoint wp = local ? new Waypoint(target.getX(),target.getY()) : path.get(index);
        if (local && !planner.isSegmentFree(
here, wp, LOCAL_CLEARANCE)) 
        {
            drive.stop();
            status("Local: aguardando nova rota A*");
            return;
        }
        double dx=wp.x-here.x,dy=wp.y-here.y,d=Math.hypot(dx,dy);
        while (!local && index<path.size()-1 && d<=INTERMEDIATE_TOLERANCE) {
            wp=path.get(++index); dx=wp.x-here.x; dy=wp.y-here.y; d=Math.hypot(dx,dy);
        }
        if (d<1e-6) { drive.stop(); path=null; return; }
        Translation2d direction=new Translation2d(dx/d,dy/d);
        boolean special = !local && !planner.isSegmentFree(here,wp);
        double speed=Math.min((local||special)?LOCAL_SPEED:MAX_SPEED,MAX_SPEED*Math.min(1.0,d/DECEL_DISTANCE));
        Translation2d liveRepulsion=lidar.getRepulsionVector(REPULSION_DISTANCE).rotateBy(pose.getRotation());
        Translation2d virtualRepulsion=mapRepulsion(here);
        // corrected() aplica REPULSION_GAIN ao vetor combinado.
        Translation2d repulsion=liveRepulsion.plus(virtualRepulsion.times(MAP_REPULSION_GAIN/REPULSION_GAIN));
        if (!Double.isFinite(repulsion.getNorm())) { drive.stop(); status("Repulsao invalida"); return; }
        for(int i=0;i<24;i++) sectorRanges[i]=lidar.getMinimumDistanceInSector(i*15,8);
        if (progressAnchor==null || Math.hypot(here.x-progressAnchor.x,here.y-progressAnchor.y)>=0.02) {
            progressAnchor=here; progressTime=now;
        }
        boolean stuck=now-progressTime>=0.8;
        Translation2d velocity=corrected(direction,speed,repulsion);
        boolean detour=stuck || !safeVelocity(here,velocity,pose);
        if (detour) {
            double slow=Math.min(speed,LOCAL_SPEED);
            Translation2d best=null;
            int[] angles={30,60,90,120,150,180};
            for(int side : new int[]{preferredSide,-preferredSide}) {
                for(int offset:angles) {
                    Translation2d candidate=corrected(direction.rotateBy(Rotation2d.fromDegrees(side*offset)),slow,repulsion);
                    if (safeVelocity(here,candidate,pose)) { best=candidate; preferredSide=side; break; }
                }
                if(best!=null) break;
            }
            if(best==null) { drive.stop(); path=null; nextPlan=now+0.5; progressAnchor=null; status("Local: corredor bloqueado"); return; }
            velocity=best; 
        }
        // Apply the corrected vector, never the original attraction alone.
        double turn = calculateHeadingCorrection(pose);
        double elapsed=timer.get()-now;
        SmartDashboard.putNumber("ArenaMap/ControlWorkMs",elapsed*1000.0);
        if(elapsed>MAX_CONTROL_GAP) { drive.stop(); status("Processamento atrasado - parado"); return; }

        drive.driveFieldOriented(
        velocity.getX(),
        velocity.getY(),
        turn);

        status(detour?"Local: contornando":local?"Local: perseguindo destino":"Seguindo waypoint "+(index+1)+"/"+path.size());
    }
    private void fail(String reason)
    {
        drive.stop();
        finished=true;status(reason);
    }
    
    public boolean reachedTarget()
    {
        return reached;
    }
    
    @Override public boolean isFinished()
    {
        return finished;
    }
    
    @Override public void end(boolean interrupted)
    {
        drive.stop();
        timer.stop();
        if(interrupted)
        {
            reached=false;status("Interrompido");
    
        }
    }


private double calculateHeadingCorrection(Pose2d pose) {

    double error = targetHeading
        .minus(pose.getRotation())
        .getDegrees();

    double turn = 0.0;

    if (Math.abs(error) > HEADING_TOLERANCE) {

        turn = error * HEADING_KP;

        turn = Math.max(
            -HEADING_MAX_OUTPUT,
            Math.min(HEADING_MAX_OUTPUT, turn)
        );
    }

    SmartDashboard.putNumber(
        "ArenaMap/TargetHeading",
        targetHeading.getDegrees()
    );

    SmartDashboard.putNumber(
        "ArenaMap/CurrentHeading",
        pose.getRotation().getDegrees()
    );

    SmartDashboard.putNumber(
        "ArenaMap/HeadingError", error
    );

    SmartDashboard.putNumber(
        "ArenaMap/HeadingCorrection", turn
    );

    return turn;
}


}
