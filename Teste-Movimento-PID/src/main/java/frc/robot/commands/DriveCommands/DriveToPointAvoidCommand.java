package frc.robot.commands.DriveCommands;

import java.util.ArrayList;
import java.util.List;

import edu.wpi.first.wpilibj.Timer;
import edu.wpi.first.wpilibj.geometry.Pose2d;
import edu.wpi.first.wpilibj.geometry.Rotation2d;
import edu.wpi.first.wpilibj.geometry.Translation2d;
import edu.wpi.first.wpilibj.trajectory.TrapezoidProfile;
import edu.wpi.first.wpilibj2.command.CommandBase;

import frc.robot.Constants.AutoConstants;
import frc.robot.Constants.LidarConstants;
import frc.robot.subsystems.LidarSubsystem;
import frc.robot.subsystems.OmnidriveSubsystem;

/**
 * Move o robo ate um ponto do campo.
 *
 * Quando encontra um obstaculo na rota direta, escolhe o lado com mais espaco
 * e calcula dois pontos intermediarios para contorna-lo. A repulsao do LiDAR
 * continua ativa como protecao adicional durante todo o movimento.
 */
public class DriveToPointAvoidCommand extends CommandBase {

    private final OmnidriveSubsystem drive;
    private final LidarSubsystem lidar;
    private final Translation2d target;

    // O comando preserva o rumo que o robo tinha ao iniciar.
    private Rotation2d targetHeading = new Rotation2d();

    // Waypoints temporarios: entrada do desvio e saida do desvio.
    private final List<Translation2d> detourWaypoints = new ArrayList<>();
    private int currentWaypointIndex = 0;
    private boolean detourPlanned = false;

    // Perfil trapezoidal recalculado para cada trecho da rota.
    private TrapezoidProfile profile;
    private TrapezoidProfile.State goalState;
    private TrapezoidProfile.State initialState;
    private final Timer profileTimer = new Timer();

    // Velocidade maxima real da base em m/s.
    private static final double kMaxLinearSpeedMetersPerSec = 0.52;

    /*
     * Distancias iniciais do contorno, em metros.
     *
     * Ajuste conforme a largura do robo e o tamanho dos obstaculos.
     * A distancia lateral precisa incluir pelo menos metade da largura
     * do robo mais uma margem de seguranca.
     */
    private static final double kDetourLateralClearanceMeters = 0.50;
    private static final double kDetourEntryOffsetMeters = 0.25;
    private static final double kDetourExitOffsetMeters = 0.45;

    public DriveToPointAvoidCommand(
            OmnidriveSubsystem drive,
            LidarSubsystem lidar,
            Translation2d target) {

        this.drive = drive;
        this.lidar = lidar;
        this.target = target;

        addRequirements(drive);
    }

    @Override
    public void initialize() {
        drive.setLedStopped(false);
        drive.setLedRunning(true);

        targetHeading = drive.getPose().getRotation();

        detourWaypoints.clear();
        currentWaypointIndex = 0;
        detourPlanned = false;

        lidar.startScan();

        initializeProfile(
                target.minus(drive.getPose().getTranslation()).getNorm()
        );
    }

    /**
     * Cria/reinicia o perfil para o trecho atual.
     * O perfil sempre parte da distancia atual e termina parado no waypoint.
     */
    private void initializeProfile(double distance) {
        TrapezoidProfile.Constraints constraints =
                new TrapezoidProfile.Constraints(
                        AutoConstants.kDriveSpeed * kMaxLinearSpeedMetersPerSec,
                        0.40
                );

        initialState = new TrapezoidProfile.State(distance, 0.0);
        goalState = new TrapezoidProfile.State(0.0, 0.0);

        profile = new TrapezoidProfile(
                constraints,
                goalState,
                initialState
        );

        profileTimer.stop();
        profileTimer.reset();
        profileTimer.start();
    }

    @Override
    public void execute() {
        Pose2d pose = drive.getPose();

        // Sem uma leitura atual do LiDAR, a condicao segura e parar.
        if (!lidar.hasScanData()) {
            drive.stop();
            return;
        }

        /*
         * Se ainda nao existe um desvio em andamento, verifica a rota direta
         * ate o destino e planeja o contorno quando necessario.
         */
        if (!detourPlanned) {
            Translation2d directError =
                    target.minus(pose.getTranslation());

            double directDistance = directError.getNorm();

            if (directDistance <= AutoConstants.kPositionTolerance) {
                drive.stop();
                return;
            }

            Translation2d directDirection =
                    directError.div(directDistance);

            double lidarCenterAngle =
                    getLidarAngleForFieldDirection(
                            directDirection,
                            pose.getRotation()
                    );

            double frontDistance =
                    lidar.getMinimumDistanceInSector(
                            lidarCenterAngle,
                            LidarConstants.kFrontSectorHalfAngleDegrees
                    );

            // Dados insuficientes no setor frontal: nao tenta adivinhar.
            if (frontDistance < 0.0) {
                drive.stop();
                return;
            }

            if (frontDistance < LidarConstants.kDecisionDistanceMeters) {
                if (!chooseDodgeSide(lidarCenterAngle)) {
                    drive.stop();
                    return;
                }

                Translation2d obstacleRobot =
                        getClosestObstaclePoint(
                                lidarCenterAngle,
                                LidarConstants.kFrontSectorHalfAngleDegrees
                        );

                if (obstacleRobot == null) {
                    drive.stop();
                    return;
                }

                // Converte o ponto detectado do referencial do robo para o campo.
                Translation2d obstacleField =
                        pose.getTranslation().plus(
                                obstacleRobot.rotateBy(pose.getRotation())
                        );

                createDetour(
                        obstacleField,
                        directDirection,
                        pose.getTranslation()
                );

                // Para um ciclo para iniciar o perfil do primeiro waypoint.
                drive.stop();
                return;
            }
        }

        // Define o alvo ativo: waypoint intermediario ou destino final.
        Translation2d activeTarget =
                detourPlanned
                        ? detourWaypoints.get(currentWaypointIndex)
                        : target;

        Translation2d error =
                activeTarget.minus(pose.getTranslation());

        double distance = error.getNorm();

        // Chegou ao waypoint atual: avanca para o proximo trecho.
        if (distance <= AutoConstants.kPositionTolerance) {
            if (detourPlanned &&
                    currentWaypointIndex < detourWaypoints.size() - 1) {

                currentWaypointIndex++;

                double nextDistance =
                        detourWaypoints.get(currentWaypointIndex)
                                .minus(pose.getTranslation())
                                .getNorm();

                initializeProfile(nextDistance);
            } else if (detourPlanned) {
                // Os dois pontos de contorno foram alcancados.
                detourPlanned = false;
                detourWaypoints.clear();
                currentWaypointIndex = 0;

                double finalDistance =
                        target.minus(pose.getTranslation()).getNorm();

                initializeProfile(finalDistance);
            }

            drive.stop();
            return;
        }

        Translation2d goalDir = error.div(distance);

        // Calcula a velocidade do perfil para o trecho ativo.
        TrapezoidProfile.State setpoint =
                profile.calculate(profileTimer.get());

        double profileSpeedFraction =
                Math.abs(setpoint.velocity) /
                        kMaxLinearSpeedMetersPerSec;

        double positionError = distance - setpoint.position;

        double speed =
                profileSpeedFraction +
                positionError * AutoConstants.kTranslationP;

        speed = Math.min(speed, AutoConstants.kDriveSpeed);

        // Evita aplicar a velocidade minima dentro da tolerancia do waypoint.
        if (distance > AutoConstants.kPositionTolerance) {
            speed = Math.max(speed, AutoConstants.kMinDriveSpeed);
        }

        Translation2d velocity = goalDir.times(speed);

        /*
         * Repulsao continua ativa como camada de seguranca.
         * getRepulsionVector retorna vetor no referencial do robo.
         */
        Translation2d repulsion =
                lidar.getRepulsionVector(
                        LidarConstants.kSafeDistanceMeters
                ).rotateBy(pose.getRotation());

        velocity = velocity.plus(
                repulsion.times(
                        LidarConstants.kAvoidGain *
                        AutoConstants.kDriveSpeed
                )
        );

        // Limita a velocidade total para nao ultrapassar o comando maximo.
        double norm = velocity.getNorm();

        if (norm > AutoConstants.kDriveSpeed) {
            velocity = velocity.times(
                    AutoConstants.kDriveSpeed / norm
            );
        }

        // Mantem o rumo original durante os trechos diretos e de desvio.
        double headingError =
                targetHeading.minus(pose.getRotation()).getDegrees();

        double turn =
                headingError * AutoConstants.kHeadingP;

        turn = Math.max(
                -AutoConstants.kMaxTurnOutput,
                Math.min(AutoConstants.kMaxTurnOutput, turn)
        );

        drive.driveFieldOriented(
                velocity.getX(),
                velocity.getY(),
                turn
        );
    }

    /**
     * Escolhe o lado com mais espaco livre.
     *
     * Convencao usada no projeto:
     * +1 = esquerda da trajetoria
     * -1 = direita da trajetoria
     */
    private boolean chooseDodgeSide(double lidarCenterAngle) {
        double leftCenter = normalizeDegrees(
                lidarCenterAngle -
                LidarConstants.kSideSectorCenterOffsetDegrees
        );

        double rightCenter = normalizeDegrees(
                lidarCenterAngle +
                LidarConstants.kSideSectorCenterOffsetDegrees
        );

        double leftMinimum =
                lidar.getMinimumDistanceInSector(
                        leftCenter,
                        LidarConstants.kSideSectorHalfAngleDegrees
                );

        double rightMinimum =
                lidar.getMinimumDistanceInSector(
                        rightCenter,
                        LidarConstants.kSideSectorHalfAngleDegrees
                );

        double leftAverage =
                lidar.getAverageDistanceInSector(
                        leftCenter,
                        LidarConstants.kSideSectorHalfAngleDegrees
                );

        double rightAverage =
                lidar.getAverageDistanceInSector(
                        rightCenter,
                        LidarConstants.kSideSectorHalfAngleDegrees
                );

        boolean leftSafe =
                leftMinimum >= LidarConstants.kMinimumSideClearanceMeters &&
                leftAverage >= 0.0;

        boolean rightSafe =
                rightMinimum >= LidarConstants.kMinimumSideClearanceMeters &&
                rightAverage >= 0.0;

        if (!leftSafe && !rightSafe) {
            return false;
        }

        if (leftSafe && rightSafe) {
            dodgeSide = (leftAverage >= rightAverage) ? 1.0 : -1.0;
        } else {
            dodgeSide = leftSafe ? 1.0 : -1.0;
        }

        return true;
    }

    // Lado escolhido para o desvio (+1 esquerda, -1 direita).
    private double dodgeSide = 1.0;

    /**
     * Retorna o ponto mais proximo encontrado no setor frontal, no referencial
     * do robo. O scanData e publico no LidarSubsystem e e atualizado por
     * hasScanData() antes desta chamada.
     */
    private Translation2d getClosestObstaclePoint(
            double centerAngleDegrees,
            int halfWidthDegrees) {

        if (lidar.scanData == null) {
            return null;
        }

        double closestDistance = Double.POSITIVE_INFINITY;
        Translation2d closestPoint = null;

        for (int offset = -halfWidthDegrees;
             offset <= halfWidthDegrees;
             offset += LidarConstants.kSectorSampleStepDegrees) {

            int angle = normalizeDegreesToInt(
                    centerAngleDegrees + offset
            );

            float rawDistance = lidar.scanData.getDistanceAt(
                    angle,
                    LidarConstants.kRayToleranceDegrees
            );

            double distance =
                    rawDistance * LidarConstants.kDistanceToMeters;

            if (rawDistance <= 0.0f ||
                    distance < LidarConstants.kMinValidMeters) {
                continue;
            }

            if (distance < closestDistance) {
                closestDistance = distance;

                Translation2d direction =
                        lidarAngleToRobotDirection(angle);

                closestPoint = direction.times(distance);
            }
        }

        return closestPoint;
    }

    /**
     * Cria os dois pontos que contornam o obstaculo.
     *
     * O primeiro fica antes do obstaculo e deslocado para o lado escolhido.
     * O segundo fica depois do obstaculo, mantendo o mesmo afastamento lateral.
     */
    private void createDetour(
            Translation2d obstacleField,
            Translation2d goalDirection,
            Translation2d robotPosition) {

        Translation2d perpendicular =
                new Translation2d(
                        -goalDirection.getY(),
                        goalDirection.getX()
                );

        Translation2d sideOffset =
                perpendicular.times(
                        dodgeSide * kDetourLateralClearanceMeters
                );

        Translation2d entry =
                obstacleField
                        .minus(goalDirection.times(kDetourEntryOffsetMeters))
                        .plus(sideOffset);

        Translation2d exit =
                obstacleField
                        .plus(goalDirection.times(kDetourExitOffsetMeters))
                        .plus(sideOffset);

        detourWaypoints.clear();
        detourWaypoints.add(entry);
        detourWaypoints.add(exit);

        currentWaypointIndex = 0;
        detourPlanned = true;

        initializeProfile(
                entry.minus(robotPosition).getNorm()
        );
    }

    /**
     * Converte a direcao do campo para o angulo correspondente no LiDAR.
     */
    private double getLidarAngleForFieldDirection(
            Translation2d fieldDirection,
            Rotation2d robotHeading) {

        Translation2d robotDirection =
                fieldDirection.rotateBy(
                        new Rotation2d(-robotHeading.getRadians())
                );

        double robotAngleDegrees =
                Math.toDegrees(
                        Math.atan2(
                                robotDirection.getY(),
                                robotDirection.getX()
                        )
                );

        return normalizeDegrees(90.0 - robotAngleDegrees);
    }

    /**
     * Converte um angulo do LiDAR para um vetor unitario no referencial do robo.
     * Mantem a mesma convencao de LidarSubsystem.lidarAngleToRobotDirection().
     */
    private Translation2d lidarAngleToRobotDirection(double lidarAngleDegrees) {
        /*
         * Convencao angular usada pelo comando e informada para o robo:
         * 0 graus = esquerda (+Y), 90 = frente (+X),
         * 180 = direita (-Y), 270 = tras (-X).
         *
         * Portanto, convertemos o angulo do LiDAR para o angulo matematico
         * do vetor no referencial do robo.
         */
        double robotAngleRadians =
                Math.toRadians(90.0 - lidarAngleDegrees);

        return new Translation2d(
                Math.cos(robotAngleRadians),
                Math.sin(robotAngleRadians)
        );
    }

    private double normalizeDegrees(double angle) {
        double normalized = angle % 360.0;

        if (normalized < 0.0) {
            normalized += 360.0;
        }

        return normalized;
    }

    private int normalizeDegreesToInt(double angle) {
        return ((int) Math.round(normalizeDegrees(angle))) % 360;
    }

    @Override
    public boolean isFinished() {
        return target.minus(
                drive.getPose().getTranslation()
        ).getNorm() <= AutoConstants.kPositionTolerance;
    }

    @Override
    public void end(boolean interrupted) {
        profileTimer.stop();
        drive.stop();
    }
}
