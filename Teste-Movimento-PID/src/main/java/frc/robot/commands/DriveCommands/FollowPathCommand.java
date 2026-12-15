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
    private final AStarPathPlanner restrictedPlanner;
    private static final double RESTRICTED_CLEARANCE = 0.18;
    private boolean restrictedMode = false;
    private final double clearance;
    private final boolean allowMotion;
    private final Timer timer = new Timer();
    private List<Waypoint> path;
    private Rotation2d heading;
    private int index;
    private boolean finished, reached;
    private double nextPlan;
    private static final double LOOKAHEAD = 0.05;
    private static final double MAX_SPEED = 1.00;
    private static final double INTERMEDIATE_TOLERANCE = 0.05;
    private static final double DECEL_DISTANCE = 0.15;
    private static final double WAYPOINT_PASS_SPEED = 0.20;
    private static final double RESTRICTED_MAX_SPEED = 0.15;
    private static final double REPULSION_DISTANCE = 0.35;
    private static final double REPULSION_GAIN = 0.40;
    private static final double MAX_REPULSION = 0.15;

    public FollowPathCommand(OmnidriveSubsystem drive, LidarSubsystem lidar,
            ArenaMap map, Translation2d target, double clearance, boolean allowMotion) {
        this.drive=drive; 
        this.lidar=lidar; 
        this.map=map; 
        this.target=target;
        this.clearance=clearance; 
        this.allowMotion=allowMotion;
        planner= new AStarPathPlanner(map, clearance);
        restrictedPlanner = new AStarPathPlanner(map,RESTRICTED_CLEARANCE);
        addRequirements(drive, lidar);
    }
    @Override public void initialize() {
        drive.setLeds(true, false);
        drive.stop(); 
        lidar.startScan(); 
        heading=drive.getPose().getRotation();
        path=null; 
        index=0; 
        finished=false; 
        restrictedMode = false;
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
    // Strict local check, including unknown cells. No assumption that grey is free.
    private boolean knownCorridor(Waypoint a, Waypoint b) 
    {
        double r=map.getResolutionMeters(), d=Math.hypot(b.x-a.x,b.y-a.y);
        int n=Math.max(1,(int)Math.ceil(d/(r/4)));
        double radius = getActiveClearance() + d / (2 * n);
        for(int i=0;i<=n;i++) 
        {
            double x=a.x+(b.x-a.x)*i/n, y=a.y+(b.y-a.y)*i/n;

            for(int cx=map.worldToCellX(x-radius);cx<=map.worldToCellX(x+radius);cx++)

                for(int cy=map.worldToCellY(y-radius);cy<=map.worldToCellY(y+radius);cy++) {
                    double dx=Math.max(0,Math.abs(x-map.cellCenterX(cx))-r/2);
                    double dy=Math.max(0,Math.abs(y-map.cellCenterY(cy))-r/2);
                    if(Math.hypot(dx,dy)<=radius && !map.isKnownFree(cx,cy)) return false;
                }
        }
        return true;
    }
    @Override public void execute() 
    {
        
        Pose2d pose=drive.getPose();
        if(timer.get()>AutoConstants.kWaypointTimeoutSeconds)
        {
            fail("Tempo limite");
            return;
        }

        int rays=lidar.updateArenaMap(map,pose);
        publishMap(pose);
        
        if(rays<180)
        {
            drive.stop();
            status("LiDAR insuficiente");
            return;
        }
        
        Waypoint here=new Waypoint(pose.getTranslation().getX(),pose.getTranslation().getY());
        if(timer.get()<2.0)
        {
            drive.stop();
            return;
        }

        if(!allowMotion || path==null || path.isEmpty()) {
            drive.stop();
            if(timer.get()<nextPlan) return;
            
            nextPlan=timer.get()+0.5;

            restrictedMode = false;

// Primeira tentativa: margem normal
path = planner.plan(
    here.x,
    here.y,
    target.getX(),
    target.getY()
);

// Segunda tentativa: margem reduzida
if (path.isEmpty()) {

    path = restrictedPlanner.plan(
        here.x,
        here.y,
        target.getX(),
        target.getY()
    );

    restrictedMode = !path.isEmpty();
}

SmartDashboard.putBoolean(
    "ArenaMap/RestrictedMode",
    restrictedMode
);

SmartDashboard.putNumber(
    "ArenaMap/ActiveClearance",
    restrictedMode ? RESTRICTED_CLEARANCE : clearance
);
            index=0;
            publishPath(here);
            if(path.isEmpty())
            {
                status("Sem rota; aguardando");
                return;}
            if(!allowMotion)
            {
                drive.stop();
                status("Rota encontrada - teste parado");
                finished= false;
            return;
            }
        }
        // Tenta recuperar a margem normal
if (restrictedMode && timer.get() >= nextPlan) {

    nextPlan = timer.get() + 0.5;

    List<Waypoint> normalPath = planner.plan(
        here.x,
        here.y,
        target.getX(),
        target.getY()
    );

    if (!normalPath.isEmpty()) {

        drive.stop();

        path = normalPath;
        index = 0;
        restrictedMode = false;

        publishPath(here);

        SmartDashboard.putBoolean(
            "ArenaMap/RestrictedMode", false
        );

        SmartDashboard.putNumber(
            "ArenaMap/ActiveClearance", clearance
        );

        status("Retornando ao modo normal");

        return;
    }
}
        Waypoint wp=path.get(index);
        double dx = wp.x-here.x, dy = wp.y-here.y, d=Math.hypot(dx,dy);
        while(index<path.size()-1 && d<=INTERMEDIATE_TOLERANCE){
            wp=path.get(++index);dx=wp.x-here.x;dy=wp.y-here.y;d=Math.hypot(dx,dy);
        }
        if(index==path.size()-1 && d<=AutoConstants.kPositionTolerance){
            drive.stop();reached=true;finished=true;status("Destino alcancado");return;
        }

        if (!getActivePlanner().isSegmentFree(here, wp))        {
            drive.stop();
            path=null;
            status("Replanejando");
            return;
        }

        double step=Math.min(LOOKAHEAD,d);
        Waypoint ahead=new Waypoint(here.x+dx/d*step,here.y+dy/d*step);
        
        if(!knownCorridor(here,ahead)){
            drive.stop();
            path=null;
            status("Corredor local desconhecido");
            return;
        }

        Translation2d direction=new Translation2d(dx/d,dy/d);
        Translation2d robotDir=direction.rotateBy(new Rotation2d().minus(pose.getRotation()));
        
        double angle=LidarConstants.kAnglePlusXDegrees+(LidarConstants.kYFollowsX?1:-1)*Math.toDegrees(Math.atan2(robotDir.getY(),robotDir.getX()));
        double front=lidar.getMinimumDistanceInSector(angle,45);
        
        if(!Double.isFinite(front)||front<clearance+LOOKAHEAD)
        {
            drive.stop();
            path=null;
            status("Protecao LiDAR");
            return;
        }
        
        double speed= MAX_SPEED * Math.min(1.0, d / DECEL_DISTANCE);
        double turn=Math.max(-AutoConstants.kMaxTurnOutput,Math.min(AutoConstants.kMaxTurnOutput,heading.minus(pose.getRotation()).getDegrees()*AutoConstants.kHeadingP));
        
        if (restrictedMode) {
            speed = Math.min(speed, RESTRICTED_MAX_SPEED);
        }
        Translation2d velocity = direction.times(speed);

// Repulsao no referencial do campo
Translation2d repulsion = lidar.getRepulsionVector(
    REPULSION_DISTANCE
).rotateBy(pose.getRotation());

repulsion = repulsion.times(
    REPULSION_GAIN * speed
);

// Limita a intensidade da repulsao
double repulsionNorm = repulsion.getNorm();

if (repulsionNorm > MAX_REPULSION) {
    repulsion = repulsion.times(
        MAX_REPULSION / repulsionNorm
    );
}

// Combina navegacao e repulsao
velocity = velocity.plus(repulsion);

// Nao ultrapassa a velocidade planejada
double norm = velocity.getNorm();

if (norm > speed) {
    velocity = velocity.times(speed / norm);
}
double velocityNorm = velocity.getNorm();

if (velocityNorm < 0.000001) {
    drive.stop();
    path = null;
    return;
}

Translation2d correctedDirection =
    velocity.times(1.0 / velocityNorm);

double correctedStep = Math.min(LOOKAHEAD, d);

Waypoint correctedAhead = new Waypoint(
    here.x + correctedDirection.getX() * correctedStep,
    here.y + correctedDirection.getY() * correctedStep
);

// Verifica o novo corredor
if (!knownCorridor(here, correctedAhead)) {
    drive.stop();
    path = null;
    status("Repulsao bloqueada");
    return;
}

        drive.driveFieldOriented(direction.getX()*speed,direction.getY()*speed,turn);
        
        status("Seguindo waypoint "+(index+1)+"/"+path.size());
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

    private double getActiveClearance() {
        return restrictedMode
            ? RESTRICTED_CLEARANCE
            : clearance;
    }
    
    private AStarPathPlanner getActivePlanner() {
        return restrictedMode
            ? restrictedPlanner
            : planner;
    }
}
