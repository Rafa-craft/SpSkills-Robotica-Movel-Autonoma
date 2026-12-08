
package frc.robot.commands.DriveCommands;

import edu.wpi.first.wpilibj.Timer;
import edu.wpi.first.wpilibj.smartdashboard.SmartDashboard;
import edu.wpi.first.wpilibj2.command.CommandBase;

import frc.robot.Constants.LidarConstants;
import frc.robot.subsystems.LidarSubsystem;
import frc.robot.subsystems.OmnidriveSubsystem;

public class AlignToWallCommand extends CommandBase {

    private final OmnidriveSubsystem drive;
    private final LidarSubsystem lidar;

    private final Timer timer = new Timer();

    private double filteredError = 0.0;
    private boolean firstReading = true;

    private int stableCycles = 0;

    public AlignToWallCommand(
            OmnidriveSubsystem drive,
            LidarSubsystem lidar) {

        this.drive = drive;
        this.lidar = lidar;

        addRequirements(drive);
    }

    @Override
    public void initialize() {

        lidar.startScan();

        timer.reset();
        timer.start();

        filteredError = 0.0;
        firstReading = true;

        stableCycles = 0;

        SmartDashboard.putString(
            "WallAlign/Status",
            "Procurando parede"
        );
    }

    @Override
    public void execute() {

        // Lê as distâncias da parede
        double[] distances =
            lidar.getFrontWallAlignmentMeasurements();

        double leftDistance = distances[0];
        double rightDistance = distances[1];
        double centerDistance = distances[2];

        // Verifica se as três leituras são válidas
        if (!validDistance(leftDistance)
            || !validDistance(rightDistance)
            || !validDistance(centerDistance)) {

            drive.stop();

            stableCycles = 0;

            SmartDashboard.putString(
                "WallAlign/Status",
                "Parede não detectada ou leitura inválida"
            );

            return;
        }

        /*
         * Estima o erro angular usando dois setores
         * simétricos em relação ao eixo frontal.
         *
         * Se a distância à direita for maior,
         * o erro será positivo e o robô girará à esquerda.
         *
         * Se a distância à esquerda for maior,
         * o erro será negativo e o robô girará à direita.
         */
        double alpha = Math.toRadians(
            LidarConstants.kWallAngleOffsetDegrees
        );

        double errorRadians =
            Math.log(rightDistance / leftDistance)
            / (2.0 * Math.tan(alpha));

        // Filtro exponencial para reduzir oscilações
        if (firstReading) {

            filteredError = errorRadians;
            firstReading = false;

        } else {

            filteredError =
                0.70 * filteredError
                + 0.30 * errorRadians;
        }

        double errorDegrees =
            Math.toDegrees(filteredError);

        // Publica informações para calibração
        SmartDashboard.putNumber(
            "WallAlign/Left (m)",
            leftDistance
        );

        SmartDashboard.putNumber(
            "WallAlign/Right (m)",
            rightDistance
        );

        SmartDashboard.putNumber(
            "WallAlign/Center (m)",
            centerDistance
        );

        SmartDashboard.putNumber(
            "WallAlign/Error (degrees)",
            errorDegrees
        );

        /*
         * Verifica se o robô já está perpendicular.
         */
        if (Math.abs(errorDegrees)
            <= LidarConstants.kWallAlignToleranceDegrees) {

            drive.stop();

            stableCycles++;

            SmartDashboard.putString(
                "WallAlign/Status",
                "Alinhado - aguardando estabilidade"
            );

            return;
        }

        stableCycles = 0;

        /*
         * Controle proporcional de giro.
         */
        double turn =
            LidarConstants.kWallAlignKp * filteredError;

        turn *= LidarConstants.kWallAlignTurnSign;

        // Limita a velocidade angular
        turn = Math.max(
            -LidarConstants.kWallAlignMaxTurn,
            Math.min(
                LidarConstants.kWallAlignMaxTurn,
                turn
            )
        );

        // Compensa o atrito quando a correção é pequena
        if (Math.abs(turn)
            < LidarConstants.kWallAlignMinTurn) {

            turn = Math.copySign(
                LidarConstants.kWallAlignMinTurn,
                turn
            );
        }

        SmartDashboard.putString(
            "WallAlign/Status",
            "Corrigindo orientação"
        );

        // Gira sem deslocar o centro do robô
        drive.driveRobotOriented(
            0.0,
            0.0,
            turn
        );
    }

    private boolean validDistance(double distance) {

        return distance >= LidarConstants.kWallMinDistanceMeters
            && distance <= LidarConstants.kWallMaxDistanceMeters;
    }

    @Override
    public boolean isFinished() {

        return stableCycles >=
                    LidarConstants.kWallAlignStableCycles
            || timer.get() >=
                    LidarConstants.kWallAlignTimeoutSeconds;
    }

    @Override
    public void end(boolean interrupted) {

        drive.stop();
        timer.stop();

        if (stableCycles >=
            LidarConstants.kWallAlignStableCycles) {

            SmartDashboard.putString(
                "WallAlign/Status",
                "Alinhamento concluído"
            );

        } else {

            SmartDashboard.putString(
                "WallAlign/Status",
                "Finalizado sem confirmar alinhamento"
            );
        }
    }
}
