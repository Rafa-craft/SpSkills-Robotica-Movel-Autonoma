package frc.robot.commands.autoCommands;

import java.util.Arrays;
import edu.wpi.first.wpilibj.Timer;
import edu.wpi.first.wpilibj.geometry.Pose2d;
import edu.wpi.first.wpilibj.geometry.Rotation2d;
import edu.wpi.first.wpilibj.geometry.Translation2d;
import edu.wpi.first.wpilibj.smartdashboard.SmartDashboard;
import edu.wpi.first.wpilibj2.command.CommandBase;
import frc.robot.Constants.ArenaConstants;
import frc.robot.subsystems.LidarSubsystem;
import frc.robot.subsystems.OmnidriveSubsystem;

/** Localiza somente na regiao Start. Robo parado, alinhado a +X, LiDAR centralizado. */
public class UpdatePoseWithLidarCommand extends CommandBase {
    private static final double BACK_WALL_X = 0.0;
    private static final double FRONT_WALL_X = 0.641;
    private static final double LEFT_BASE_Y = 2.000;
    private static final double RIGHT_BASE_Y = 0.300;
    private static final double SCAN_TIME = 1.0;
    private static final double TIMEOUT = 3.0;
    private static final double SAMPLE_PERIOD = 0.10;
    private static final int SAMPLE_COUNT = 5;
    private static final double MAX_CORRECTION = 0.08;
    private static final double MAX_ERROR = 0.04;
    private static final double MAX_SPREAD = 0.02;
    private static final double MIN_CLEARANCE = 0.23;

    private final OmnidriveSubsystem drive;
    private final LidarSubsystem lidar;
    private final Timer timer = new Timer();
    private final double[][] readings = new double[4][SAMPLE_COUNT];
    private int count;
    private double nextSample;
    private boolean success, finished;
    private Pose2d correctedPose;
    private String lastReason;

    public UpdatePoseWithLidarCommand(OmnidriveSubsystem drive, LidarSubsystem lidar) {
        this.drive = drive;
        this.lidar = lidar;
        addRequirements(drive, lidar);
    }

    @Override public void initialize() {
        drive.stop();
        lidar.startScan();
        success = finished = false;
        correctedPose = null;
        count = 0;
        nextSample = SCAN_TIME;
        lastReason = "Aguardando LiDAR";
        timer.stop(); timer.reset(); timer.start();
        SmartDashboard.putBoolean("Localization/Success", false);
        SmartDashboard.putNumber("Localization/Samples", 0);
        SmartDashboard.putNumber("Localization/X", Double.NaN);
        SmartDashboard.putNumber("Localization/Y", Double.NaN);
        status("Medindo - robo parado");
        if (Math.abs(Math.IEEEremainder(ArenaConstants.kStartHeadingDegrees, 360.0)) > 1e-6) {
            finished = true;
            status("Start exige orientacao +X (0 graus)");
        }
    }

    @Override public void execute() {
        drive.stop();
        if (finished) return;
        double now = timer.get();
        if (now >= TIMEOUT) {
            finished = true;
            status("Localizacao rejeitada: " + lastReason);
            return;
        }
        if (now < nextSample) return;
        nextSample = now + SAMPLE_PERIOD;

        // Setor zero: solicita o raio cardinal, sem procurar o menor em um arco.
        // O LidarSubsystem aplica a tolerancia angular configurada em Constants.
        // As quatro chamadas podem consultar scans diferentes; o robo fica parado.
        Translation2d back = lidar.getClosestPointInSector(180, 0);
        Translation2d front = lidar.getClosestPointInSector(0, 0);
        Translation2d left = lidar.getClosestPointInSector(270, 0);
        Translation2d right = lidar.getClosestPointInSector(90, 0);
        if (back == null || front == null || left == null || right == null) {
            rejectSample("Raio cardinal ausente"); return;
        }
        double b = -back.getX(), f = front.getX(), l = left.getY(), r = -right.getY();
        SmartDashboard.putNumber("Localization/Back180", b);
        SmartDashboard.putNumber("Localization/Front0", f);
        SmartDashboard.putNumber("Localization/Left270", l);
        SmartDashboard.putNumber("Localization/Right90", r);
        if (!validRange(b) || !validRange(f) || !validRange(l) || !validRange(r)) {
            rejectSample("Distancia invalida ou muito proxima"); return;
        }
        double xb = BACK_WALL_X + b, xf = FRONT_WALL_X - f;
        double yl = LEFT_BASE_Y - l, yr = RIGHT_BASE_Y + r;
        if (Math.abs(xb-xf) > MAX_ERROR || Math.abs(yl-yr) > MAX_ERROR) {
            rejectSample("Paredes opostas nao concordam"); return;
        }
        double x = (xb+xf)/2.0, y = (yl+yr)/2.0;
        if (!validPosition(x,y)) {
            rejectSample("Pose fora da regiao Start ou sem folga"); return;
        }
        readings[0][count] = b; readings[1][count] = f;
        readings[2][count] = l; readings[3][count] = r;
        count++;
        SmartDashboard.putNumber("Localization/Samples", count);
        if (count < SAMPLE_COUNT) return;

        double[] median = new double[4];
        for (int i=0; i<4; i++) {
            double[] sorted = readings[i].clone();
            Arrays.sort(sorted);
            if (sorted[SAMPLE_COUNT-1]-sorted[0] > MAX_SPREAD) {
                rejectSample("Leituras instaveis"); return;
            }
            median[i] = sorted[SAMPLE_COUNT/2];
        }
        xb = BACK_WALL_X + median[0]; xf = FRONT_WALL_X - median[1];
        yl = LEFT_BASE_Y - median[2]; yr = RIGHT_BASE_Y + median[3];
        SmartDashboard.putNumber("Localization/ErrorX", Math.abs(xb-xf));
        SmartDashboard.putNumber("Localization/ErrorY", Math.abs(yl-yr));
        x = (xb+xf)/2.0; y = (yl+yr)/2.0;
        if (Math.abs(xb-xf)>MAX_ERROR || Math.abs(yl-yr)>MAX_ERROR || !validPosition(x,y)) {
            rejectSample("Medianas inconsistentes"); return;
        }
        // A orientacao fisica deve estar alinhada antes de iniciar. Zerar nao alinha o robo.
        // resetHeading() tambem zera a odometria; por isso vem ANTES de resetPose().
        drive.resetHeading();
        correctedPose = new Pose2d(x,y,Rotation2d.fromDegrees(ArenaConstants.kStartHeadingDegrees));
        drive.resetPose(correctedPose);
        SmartDashboard.putNumber("Localization/X", x);
        SmartDashboard.putNumber("Localization/Y", y);
        SmartDashboard.putNumber("Localization/DeltaX", x-ArenaConstants.kStartX);
        SmartDashboard.putNumber("Localization/DeltaY", y-ArenaConstants.kStartY);
        success = finished = true;
        SmartDashboard.putBoolean("Localization/Success", true);
        status("Pose corrigida");
    }

    private static boolean validRange(double d) {
        return Double.isFinite(d) && d >= MIN_CLEARANCE && d <= 2.0;
    }
    private static boolean validPosition(double x,double y) {
        // As duas bases se sobrepoem em X no intervalo [0.200,0.470].
        // Folga adicional nas extremidades para evitar associacao com quinas.
        return Double.isFinite(x) && Double.isFinite(y)
            && Math.abs(x-ArenaConstants.kStartX)<=MAX_CORRECTION
            && Math.abs(y-ArenaConstants.kStartY)<=MAX_CORRECTION
            && x>=0.220 && x<=0.450 && y>=1.200
            && x-BACK_WALL_X>=MIN_CLEARANCE && FRONT_WALL_X-x>=MIN_CLEARANCE
            && LEFT_BASE_Y-y>=MIN_CLEARANCE && y-RIGHT_BASE_Y>=MIN_CLEARANCE;
    }
    private void rejectSample(String reason) {
        count=0; lastReason=reason;
        SmartDashboard.putNumber("Localization/Samples", 0);
        status(reason);
    }
    private void status(String s) { SmartDashboard.putString("Localization/Status",s); }
    public boolean wasSuccessful() { return success; }
    /** Retorna null ate uma localizacao valida. */
    public Pose2d getCorrectedPose() { return correctedPose; }
    @Override public boolean isFinished() { return finished; }
    @Override public void end(boolean interrupted) {
        drive.stop(); timer.stop();
        if (interrupted) {
            success=false; finished=true; correctedPose=null;
            SmartDashboard.putBoolean("Localization/Success",false);
            status("Localizacao interrompida");
        }
    }
}
