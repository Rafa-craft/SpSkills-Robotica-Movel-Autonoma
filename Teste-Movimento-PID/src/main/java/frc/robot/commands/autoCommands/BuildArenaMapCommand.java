package frc.robot.commands.autoCommands;

import edu.wpi.first.wpilibj.Timer;
import edu.wpi.first.wpilibj.geometry.Pose2d;
import edu.wpi.first.wpilibj.geometry.Rotation2d;
import edu.wpi.first.wpilibj.smartdashboard.SmartDashboard;
import edu.wpi.first.wpilibj2.command.CommandBase;

import frc.robot.Constants.ArenaConstants;
import frc.robot.navigation.ArenaMap;
import frc.robot.subsystems.LidarSubsystem;
import frc.robot.subsystems.OmnidriveSubsystem;

/** Faz uma varredura estacionaria e atualiza o mapa da arena. */
public class BuildArenaMapCommand extends CommandBase {

    private static final double SCAN_DURATION_SECONDS = 2.0;
    private static final int MINIMUM_VALID_RAYS = 120;

    private final OmnidriveSubsystem drive;
    private final LidarSubsystem lidar;
    private final ArenaMap arenaMap;
    private final Timer timer = new Timer();
    private int validRays;

    public BuildArenaMapCommand(
            OmnidriveSubsystem drive,
            LidarSubsystem lidar,
            ArenaMap arenaMap) {
        this.drive = drive;
        this.lidar = lidar;
        this.arenaMap = arenaMap;
        addRequirements(drive, lidar);
    }

    @Override
    public void initialize() {
        drive.stop();
        // A origem da odometria e definida no centro do robo, em metros.
        drive.resetPose(new Pose2d(
                ArenaConstants.kStartX,
                ArenaConstants.kStartY,
                Rotation2d.fromDegrees(ArenaConstants.kStartHeadingDegrees)
        ));
        arenaMap.clearLidarEvidence();
        lidar.startScan();
        validRays = 0;
        timer.reset();
        timer.start();
        SmartDashboard.putString("ArenaMap/Status", "Coletando varreduras");
    }

    @Override
    public void execute() {
        validRays = lidar.updateArenaMap(arenaMap, drive.getPose());
    }

    @Override
    public boolean isFinished() {
        return timer.get() >= SCAN_DURATION_SECONDS;
    }

    @Override
    public void end(boolean interrupted) {
        timer.stop();
        drive.stop();
        SmartDashboard.putString("ArenaMap/Grid", arenaMap.toAsciiString());
        SmartDashboard.putString("ArenaMap/Legenda", "# ocupado | . livre | ? desconhecido");
        if (interrupted) {
            SmartDashboard.putString("ArenaMap/Status", "Mapeamento interrompido");
        } else if (validRays >= MINIMUM_VALID_RAYS) {
            SmartDashboard.putString("ArenaMap/Status", "Varredura coletada - conferir mapa");
        } else {
            SmartDashboard.putString("ArenaMap/Status", "Poucas leituras validas - verificar LiDAR");
        }
    }
}
