package frc.robot.commands.DriveCommands;

import java.util.List;
import edu.wpi.first.wpilibj.Timer;
import edu.wpi.first.wpilibj.geometry.Pose2d;
import edu.wpi.first.wpilibj.geometry.Translation2d;
import edu.wpi.first.wpilibj.geometry.Rotation2d;
import edu.wpi.first.wpilibj.smartdashboard.SmartDashboard;
import edu.wpi.first.wpilibj2.command.CommandBase;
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
    private static final double LOCAL_CLEARANCE = 0.23;
    private static final double LOCAL_SPEED = 0.5;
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
    private static final double LOOKAHEAD = 0.02;
    private static final double MAX_SPEED = 0.30;
    private static final double INTERMEDIATE_TOLERANCE = 0.05;
    private static final double DECEL_DISTANCE = 0.15;
    private static final double REPULSION_DISTANCE = 0.32;
    private static final double REPULSION_GAIN = 1.0;
    private static final double MAX_REPULSION = 0.32;

    public FollowPathCommand(OmnidriveSubsystem drive, LidarSubsystem lidar,
            ArenaMap map, Translation2d target, double clearance, boolean allowMotion) {
        this.drive=drive; 
        this.lidar=lidar; 
        this.map=map; 
        this.target=target;
        this.clearance=Math.max(0.23,clearance); 
        this.allowMotion=allowMotion;
        planner= new AStarPathPlanner(map, this.clearance);
        addRequirements(drive, lidar);
    }
    @Override public void initialize() {
        drive.stop(); 
        lidar.startScan(); 
        path=null; 
        index=0; 
        finished=false; 
        progressAnchor=null; progressTime=0; preferredSide=1;
        SmartDashboard.putBoolean("ArenaMap/RestrictedMode",false);
        reached=false; 
        nextPlan=2.0;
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
        int rays = lidar.updateArenaMap(map,pose);
        publishMap(pose);
        if (rays < 180) { drive.stop(); status("LiDAR insuficiente"); return; }
        Waypoint here = new Waypoint(pose.getTranslation().getX(),pose.getTranslation().getY());
        if (now < 2.0) { drive.stop(); return; }
        double goalDistance = Math.hypot(target.getX()-here.x,target.getY()-here.y);
        if (!Double.isFinite(goalDistance)) { fail("Pose invalida"); return; }
        if (allowMotion && goalDistance <= AutoConstants.kPositionTolerance) {
            drive.stop(); reached=true; finished=true; status("Destino alcancado"); return;
        }
        if (path != null && !path.isEmpty()) {
            Waypoint wp = path.get(index);
            double segmentDistance = Math.hypot(wp.x-here.x,wp.y-here.y);
            boolean endpoint = index==0 || (index==path.size()-1 && Math.hypot(wp.x-target.getX(),wp.y-target.getY())<1e-6);
            if (!planner.isSegmentFree(here,wp) && !(endpoint && segmentDistance<=0.30 && planner.isSegmentFree(here,wp,LOCAL_CLEARANCE))) path=null;
            else if(index==path.size()-1 && segmentDistance<=INTERMEDIATE_TOLERANCE && Math.hypot(wp.x-target.getX(),wp.y-target.getY())>1e-6) {
                path=null; nextPlan=now+0.5;
            }
        }
        if ((!allowMotion || path==null || path.isEmpty()) && now>=nextPlan) {
            nextPlan=now+0.5;
            path=planner.plan(here.x,here.y,target.getX(),target.getY());
            index=0; publishPath(here);
        }
        boolean local = path==null || path.isEmpty();
        if (!local && index==path.size()-1 && Math.hypot(path.get(index).x-target.getX(),path.get(index).y-target.getY())>1e-6 && Math.hypot(path.get(index).x-here.x,path.get(index).y-here.y)<=INTERMEDIATE_TOLERANCE) { path=null; local=true; }
        SmartDashboard.putBoolean("ArenaMap/LocalPursuit",local);
        if (!allowMotion) { drive.stop(); status(local?"Sem rota - teste parado":"Rota encontrada - teste parado"); return; }
        Waypoint wp = local ? new Waypoint(target.getX(),target.getY()) : path.get(index);
        double dx=wp.x-here.x,dy=wp.y-here.y,d=Math.hypot(dx,dy);
        while (!local && index<path.size()-1 && d<=INTERMEDIATE_TOLERANCE) {
            wp=path.get(++index); dx=wp.x-here.x; dy=wp.y-here.y; d=Math.hypot(dx,dy);
        }
        if (d<1e-6) { drive.stop(); path=null; return; }
        Translation2d direction=new Translation2d(dx/d,dy/d);
        boolean special = !local && !planner.isSegmentFree(here,wp);
        double speed=Math.min((local||special)?LOCAL_SPEED:MAX_SPEED,MAX_SPEED*Math.min(1.0,d/DECEL_DISTANCE));
        Translation2d repulsion=lidar.getRepulsionVector(REPULSION_DISTANCE).rotateBy(pose.getRotation());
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
            if(best==null) { drive.stop(); path=null; status("Local: corredor bloqueado"); return; }
            velocity=best; path=null;
        }
        // Apply the corrected vector, never the original attraction alone.
        drive.driveFieldOriented(velocity.getX(),velocity.getY(),0.0);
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

}
