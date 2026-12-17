package frc.robot.commands.autoCommands;

import edu.wpi.first.wpilibj.geometry.Translation2d;
import edu.wpi.first.wpilibj.smartdashboard.SmartDashboard;
import edu.wpi.first.wpilibj2.command.CommandBase;
import frc.robot.Constants.ArenaConstants;
import frc.robot.commands.DriveCommands.FollowPathCommand;
import frc.robot.commands.DriveCommands.BlinkLed;
import frc.robot.navigation.ArenaMap;
import frc.robot.subsystems.LidarSubsystem;
import frc.robot.subsystems.OmnidriveSubsystem;

/** Teste de arena: Start -> C -> A -> B -> D -> Start. Alinhar fisicamente em +X antes de iniciar. */
public class TestArenaAutoCommand extends CommandBase {
    private static final double CLEARANCE = 0.22;
    private final OmnidriveSubsystem drive;
    private final LidarSubsystem lidar;
    private final ArenaMap map;
    private final boolean allowMotion;
    private final BlinkLed blinkLed;
    private final String[] names = {"A", "B", "C", "A","D","B", "Inicio"};
    private final Translation2d[] targets = {
        //new Translation2d(ArenaConstants.kStartX + 0.50, ArenaConstants.kStartY),
        new Translation2d(ArenaConstants.kPointAX, ArenaConstants.kPointAY),
        new Translation2d(ArenaConstants.kPointBX, ArenaConstants.kPointBY),
        new Translation2d(ArenaConstants.kPointCX, ArenaConstants.kPointCY), 
        new Translation2d(ArenaConstants.kPointAX, ArenaConstants.kPointAY),
        new Translation2d(ArenaConstants.kPointDX, ArenaConstants.kPointDY),
        new Translation2d(ArenaConstants.kPointBX, ArenaConstants.kPointBY),
        new Translation2d(ArenaConstants.kStartX, ArenaConstants.kStartY)
    };
    private FollowPathCommand leg;
    private UpdatePoseWithLidarCommand localization;
    private int index;
    private boolean finished, success, pausing;

    public TestArenaAutoCommand(OmnidriveSubsystem drive, LidarSubsystem lidar,
            ArenaMap map, boolean allowMotion) {
        this.drive = drive;
        this.lidar = lidar;
        this.map = map;
        this.allowMotion = allowMotion;
        this.blinkLed = new BlinkLed(drive);
        addRequirements(drive, lidar);
    }

    @Override public void initialize() {
        drive.stop();
        drive.setLeds(true, false);
        // Localizacao parada antes de zerar a odometria e mapear.
        index = 0;
        finished = success = pausing = false;
        leg = null;
        drive.setLedReset(false);
        SmartDashboard.putString("Auto/Rota teste", "Inicio -> C -> A -> B -> D -> Inicio");
        SmartDashboard.putBoolean("Auto/Teste concluido", false);
        SmartDashboard.putNumber("Auto/Pontos alcancados", 0);
        SmartDashboard.putString("Auto/Destino atual", "Localizando Start");
        SmartDashboard.putString("Auto/Teste status", "Localizacao inicial");
        localization = new UpdatePoseWithLidarCommand(drive, lidar);
        localization.initialize();
    }

    private void startLeg() {
        SmartDashboard.putString("Auto/Destino atual", names[index]);
        SmartDashboard.putString("Auto/Teste status", "Navegando para " + names[index]);
        leg = new FollowPathCommand(drive, lidar, map, targets[index], CLEARANCE, allowMotion);
        leg.initialize();
    }

    @Override public void execute() {
        if (finished) return;
        if (localization != null) {
            localization.execute();
            if (!localization.isFinished()) return;
            boolean ok = localization.wasSuccessful();
            localization.end(false);
            localization = null;
            if (!ok) {
                finished = true;
                SmartDashboard.putString("Auto/Teste status", "Localizacao rejeitada");
                return;
            }
            map.clearLidarEvidence();
            startLeg();
            return;
        }
        if (pausing) {
            // O comando pai possui os subsistemas; nao agendar BlinkLed separadamente.
            blinkLed.execute();
            if (!blinkLed.isFinished()) return;
            blinkLed.end(false);
            pausing = false;
            if (index == targets.length) {
                success = finished = true;
                SmartDashboard.putBoolean("Auto/Teste concluido", true);
                SmartDashboard.putString("Auto/Teste status", "Concluido - retorno ao inicio");
            } else {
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
        // Piscar somente apos chegada confirmada, inclusive no retorno ao Start.
        pausing = true;
        blinkLed.initialize();
        SmartDashboard.putString("Auto/Teste status", "LED Reset - pausa de 5 s em " + names[index - 1]);
    }

    @Override public boolean isFinished() { return finished; }

    @Override public void end(boolean interrupted) {
        if (localization != null) { localization.end(true); localization = null; }
        if (leg != null) { leg.end(true); leg = null; }
        if (pausing) { blinkLed.end(true); pausing = false; }
        drive.stop();
        drive.setLedReset(false);
        if (interrupted) {
            success = false;
            SmartDashboard.putString("Auto/Teste status", "Interrompido");
        }
        SmartDashboard.putBoolean("Auto/Teste concluido", success);
    }
}
