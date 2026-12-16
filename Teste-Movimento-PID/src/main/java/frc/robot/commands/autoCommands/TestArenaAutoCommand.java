package frc.robot.commands.autoCommands;

import edu.wpi.first.wpilibj.Timer;
import edu.wpi.first.wpilibj.geometry.Pose2d;
import edu.wpi.first.wpilibj.geometry.Rotation2d;
import edu.wpi.first.wpilibj.geometry.Translation2d;
import edu.wpi.first.wpilibj.smartdashboard.SmartDashboard;
import edu.wpi.first.wpilibj2.command.CommandBase;
import frc.robot.Constants.ArenaConstants;
import frc.robot.commands.DriveCommands.FollowPathCommand;
import frc.robot.navigation.ArenaMap;
import frc.robot.subsystems.LidarSubsystem;
import frc.robot.subsystems.OmnidriveSubsystem;

/** Teste de arena: A, B, C, D e retorno. Posicionar e alinhar antes de iniciar. */
public class TestArenaAutoCommand extends CommandBase {
    private static final double CLEARANCE = 0.25;
    private static final double PAUSE_SECONDS = 3.0;
    private final OmnidriveSubsystem drive;
    private final LidarSubsystem lidar;
    private final ArenaMap map;
    private final boolean allowMotion;
    private final Timer pauseTimer = new Timer();
    private final String[] names = {"A", "B", "C", "D", "Inicio"};
    private final Translation2d[] targets = {
        //new Translation2d(ArenaConstants.kStartX + 0.50, ArenaConstants.kStartY),
        new Translation2d(ArenaConstants.kPointAX, ArenaConstants.kPointAY),
        new Translation2d(ArenaConstants.kPointBX, ArenaConstants.kPointBY),
        new Translation2d(ArenaConstants.kPointCX, ArenaConstants.kPointCY),
        new Translation2d(ArenaConstants.kPointDX, ArenaConstants.kPointDY),
        new Translation2d(ArenaConstants.kStartX, ArenaConstants.kStartY) 
    };
    private FollowPathCommand leg;
    private int index;
    private boolean finished, success, pausing;

    public TestArenaAutoCommand(OmnidriveSubsystem drive, LidarSubsystem lidar,
            ArenaMap map, boolean allowMotion) {
        this.drive = drive;
        this.lidar = lidar;
        this.map = map;
        this.allowMotion = allowMotion;
        addRequirements(drive, lidar);
    }

    @Override public void initialize() {
        drive.stop();
        drive.setLeds(true, false);
        drive.resetHeading();
        drive.resetPose(new Pose2d(ArenaConstants.kStartX, ArenaConstants.kStartY,
            Rotation2d.fromDegrees(ArenaConstants.kStartHeadingDegrees)));
        map.clearLidarEvidence();
        lidar.startScan();
        index = 0;
        finished = success = pausing = false;
        leg = null;
        pauseTimer.stop();
        pauseTimer.reset();
        SmartDashboard.putString("Auto/Rota teste", "Inicio -> A -> B -> C -> D -> Inicio");
        SmartDashboard.putBoolean("Auto/Teste concluido", false);
        SmartDashboard.putNumber("Auto/Pontos alcancados", 0);
        startLeg();
    }

    private void startLeg() {
        SmartDashboard.putString("Auto/Destino atual", names[index]);
        SmartDashboard.putString("Auto/Teste status", "Navegando para " + names[index]);
        leg = new FollowPathCommand(drive, lidar, map, targets[index], CLEARANCE, allowMotion);
        leg.initialize();
    }

    @Override public void execute() {
        if (finished) return;
        if (pausing) {
            drive.stop();
            if (pauseTimer.get() >= PAUSE_SECONDS) {
                pauseTimer.stop();
                pausing = false;
                startLeg();
            }
            return;
        }
        leg.execute();
        if (!leg.isFinished()) return;
        boolean reached = leg.reachedTarget();
        leg.end(false);
        leg = null;
        drive.stop();
        if (!reached) {
            finished = true;
            SmartDashboard.putString("Auto/Teste status", "Falha no trecho: " + names[index]);
            return;
        }
        SmartDashboard.putNumber("Auto/Pontos alcancados", index + 1);
        index++;
        if (index == targets.length) {
            success = finished = true;
            SmartDashboard.putBoolean("Auto/Teste concluido", true);
            SmartDashboard.putString("Auto/Teste status", "Concluido - retorno ao inicio");
            return;
        }
        pausing = true;
        pauseTimer.reset();
        pauseTimer.start();
        SmartDashboard.putString("Auto/Teste status", "Pausa em " + names[index - 1]);
    }

    @Override public boolean isFinished() { return finished; }

    @Override public void end(boolean interrupted) {
        if (leg != null) { leg.end(true); leg = null; }
        pauseTimer.stop();
        drive.stop();
        if (interrupted) {
            success = false;
            SmartDashboard.putString("Auto/Teste status", "Interrompido");
        }
        SmartDashboard.putBoolean("Auto/Teste concluido", success);
    }
}
