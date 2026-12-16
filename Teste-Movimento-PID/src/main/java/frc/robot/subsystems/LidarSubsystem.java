package frc.robot.subsystems;

import com.studica.frc.LidarMini;
import edu.wpi.first.wpilibj.geometry.Pose2d;
import edu.wpi.first.wpilibj.geometry.Translation2d;
import edu.wpi.first.wpilibj.smartdashboard.SmartDashboard;
import edu.wpi.first.wpilibj2.command.SubsystemBase;
import frc.robot.Constants.LidarConstants;
import frc.robot.navigation.ArenaMap;

public class LidarSubsystem extends SubsystemBase {
  
  private final LidarMini lidarMini;
  public LidarMini.ScanData scanData;
  public boolean scanning = false;

  // Controla qual ângulo está sendo lido no ciclo atual (de 0 a 355 graus)
  private int currentScanAngle = 0;

  public LidarSubsystem() {
    lidarMini = new LidarMini(LidarMini.Port.kUSB1);
  }

  public void startScan() {
    if (!scanning) {
      lidarMini.start();
      scanning = true;
    }
  }

  public void stopScan() {
    if (scanning) {
      lidarMini.stop();
      scanning = false;
    }
  }

  /**
 * Calcula a correção de giro (wz) para manter a lateral direita (90°)
 * perfeitamente perpendicular à parede da arena.
 *
 * @return velocidade angular wz (-kMaxTurnOutput a +kMaxTurnOutput)
 */
public double getWallAlignmentTurnOutput() {
  if (!scanning) return 0.0;
  
  scanData = lidarMini.getData();
  if (scanData == null) return 0.0;

  // Lê três pontos na lateral direita: 75° (frente-direita), 90° (meio) e 105° (trás-direita)
  float d75 = scanData.getDistanceAt(75, 2);
  float d90 = scanData.getDistanceAt(90, 2);
  float d105 = scanData.getDistanceAt(105, 2);

  // Proteção: se algum raio falhar (<= 0) ou estiver muito longe (fora da parede), não gira
  if (d75 <= 0.05f || d90 <= 0.05f || d105 <= 0.05f) {
    return 0.0;
  }

  // Checagem de quina ou obstáculo irregular:
  // Em uma parede reta, d90 DEVE ser menor que a média de d75 e d105.
  // Se d90 for maior, o LiDAR está olhando para uma quina externa ou buraco.
  float mediaPontas = (d75 + d105) / 2.0f;
  if (d90 > mediaPontas) {
    return 0.0; // Ignora a leitura para o robô não girar loucamente numa quina
  }

  // Erro de simetria: se d75 == d105, erro é zero (robô perpendicular)
  double erro = d105 - d75;

  // Ganho proporcional (ajuste conforme a unidade do seu LiDAR:
  // Se o LiDAR retorna em mm, use algo como 0.002. Se for em metros, use 2.0)
  double kWallAlignP = 0.002; 
  double turn = erro * kWallAlignP;

  // Limita a velocidade máxima de giro para não desestabilizar o movimento
  double maxTurn = 0.15;
  return Math.max(-maxTurn, Math.min(maxTurn, turn));
}


  public void putDataLidar() {
    if (!scanning) return;
    scanData = lidarMini.getData();
    if (scanData == null) return;

  
    float d = scanData.getDistanceAt(90, 2);
    // Arredonda para 2 casas decimais no SmartDashboard
    double distLimpa = Math.round(d * 100.0) / 100.0;
    SmartDashboard.putNumber("LidarSubsystem/ Distance limpa 90deg", distLimpa);
    for(int i =179; i <= 360; i++){
      
      SmartDashboard.putNumber("LidarSubsystem/ Distance []" + i + "Degree", scanData.getDistanceAt(i, 1));

    }
  }
  public double alingmentToWall(int angulo)
  {
    if (!scanning) return 0.0;
  
    scanData = lidarMini.getData();
    if (scanData == null) return 0.0;
    double menorDistancia = scanData.getDistanceAt(angulo - 30, 3);
    int menorAngulo = 0;
    int correcao = 0;

    for(int i = angulo -30; angulo >= angulo + 30; i+=6)
    {
      if(menorDistancia > scanData.getDistanceAt(i, 3) )
      {
        menorDistancia = scanData.getDistanceAt(i, 3);
        menorAngulo = i;
      }
    }

    if(menorAngulo != 270)
    {
      correcao = menorAngulo - 270;
    } else {
      return 0;
    }
    
    return correcao;
    
  }

  @Override
  public void periodic ()
  {
    publishCalibrationData();

  }

  /**
 * Obtém a leitura mais recente do LiDAR.
 */
private LidarMini.ScanData getCurrentScanData() {
  if (!scanning) {
      return null;
  }

  scanData = lidarMini.getData();
  return scanData;
}

/**
* Verifica se o LiDAR está fornecendo dados.
*/
public boolean hasScanData() {
  return getCurrentScanData() != null;
}

/**
* Normaliza um ângulo para o intervalo de 0 a 359 graus.
*/
private static int normalizeLidarAngle(double angle) {
  int normalized = (int) Math.round(angle) % 360;

  if (normalized < 0) {
      normalized += 360;
  }

  return normalized;
}

/**
* Retorna a menor distância encontrada em um setor angular.
*
* @param centerAngleDegrees centro do setor
* @param halfWidthDegrees metade da abertura do setor
* @return menor distância em metros ou -1 se não houver leituras suficientes
*/
public double getMinimumDistanceInSector(
      double centerAngleDegrees,
      int halfWidthDegrees) {

  LidarMini.ScanData data = getCurrentScanData();

  if (data == null) {
      return -1.0;
  }

  double minimumDistance = Double.POSITIVE_INFINITY;
  int validSamples = 0;

  for (int offset = -halfWidthDegrees;
       offset <= halfWidthDegrees;
       offset += LidarConstants.kSectorSampleStepDegrees) {

      int angle = normalizeLidarAngle(
              centerAngleDegrees + offset
      );

      double distance = getDistanceMeters(
              data,
              angle,
              LidarConstants.kRayToleranceDegrees
      );

      if (distance < LidarConstants.kMinValidMeters) {
          continue;
      }

      minimumDistance = Math.min(
              minimumDistance,
              distance
      );

      validSamples++;
  }

  if (validSamples < LidarConstants.kMinimumValidSectorSamples) {
      return -1.0;
  }

  return minimumDistance;
}

/**
* Calcula a distância média de um setor angular.
* Leituras muito distantes são limitadas para evitar
* que uma leitura extrema domine a comparação.
*
* @return distância média em metros ou -1 se não houver dados suficientes
*/
public double getAverageDistanceInSector(
      double centerAngleDegrees,
      int halfWidthDegrees) {

  LidarMini.ScanData data = getCurrentScanData();

  if (data == null) {
      return -1.0;
  }

  double sum = 0.0;
  int validSamples = 0;

  for (int offset = -halfWidthDegrees;
       offset <= halfWidthDegrees;
       offset += LidarConstants.kSectorSampleStepDegrees) {

      int angle = normalizeLidarAngle(
              centerAngleDegrees + offset
      );

      double distance = getDistanceMeters(
              data,
              angle,
              LidarConstants.kRayToleranceDegrees
      );

      if (distance < LidarConstants.kMinValidMeters) {
          continue;
      }

      sum += Math.min(
              distance,
              LidarConstants.kDecisionDistanceMeters
      );

      validSamples++;
  }

  if (validSamples < LidarConstants.kMinimumValidSectorSamples) {
      return -1.0;
  }

  return sum / validSamples;
}

  /**
   * Vetor de repulsão no referencial do ROBÔ (mesmos eixos de driveRobotOriented), apontando
   * para longe dos obstáculos mais perto que safeDistanceMeters. O módulo vai de 0 (nada por
   * perto) até 1 (encostado). Retorna zero se o LiDAR não estiver escaneando.
   *
   * <p>Corrige a versão anterior: ela somava 90 (graus) a um ângulo em radianos e dependia de
   * adivinhar a unidade do sensor. Agora a unidade e a orientação vêm de {@link LidarConstants}.
   *
   * @param safeDistanceMeters distância (m) abaixo da qual um obstáculo empurra o robô
   * @return vetor de repulsão, módulo de 0 a 1
   */
  public Translation2d getRepulsionVector(double safeDistanceMeters) {

    if (!scanning) {
        return new Translation2d();
    }

    scanData = lidarMini.getData();

    if (scanData == null) {
        return new Translation2d();
    }

    double sumX = 0.0;
    double sumY = 0.0;

    for (int angle = 0;
         angle < 360;
         angle += LidarConstants.kRayStepDegrees) {

        double distance = getDistanceMeters(
            scanData,
            angle,
            LidarConstants.kRayToleranceDegrees
        );

        if (distance < LidarConstants.kMinValidMeters ||
            distance >= safeDistanceMeters) {
            continue;
        }

        // Quanto mais próximo o obstáculo,
        // maior será a força de repulsão.
        double strength =
            (safeDistanceMeters - distance) / safeDistanceMeters;

        Translation2d obstacleDirection =
            lidarAngleToRobotDirection(angle);

        // Força contrária à posição do obstáculo.
        sumX -= obstacleDirection.getX() * strength;
        sumY -= obstacleDirection.getY() * strength;
    }

    Translation2d repulsion =
        new Translation2d(sumX, sumY);

    // Limita a força resultante ao intervalo de 0 a 1.
    double norm = repulsion.getNorm();

    if (norm > 1.0) {
        repulsion = repulsion.div(norm);
    }

    return repulsion;
 }

  /** Distância em metros no ângulo pedido; 0.0 quando a leitura é inválida. */
  private static double getDistanceMeters(
      LidarMini.ScanData data, int lidarAngleDegrees, int toleranceDegrees) {
    float raw = data.getDistanceAt(lidarAngleDegrees, toleranceDegrees);
    return (raw > 0.0f) ? raw * LidarConstants.kDistanceToMeters : 0.0;
  }

  /**
   * Converte um ângulo do LiDAR (graus) na direção correspondente no referencial do robô.
   * Os eixos +X e +Y da odometria apontam para kAnglePlusXDegrees e kAnglePlusYDegrees.
   */
  private static Translation2d lidarAngleToRobotDirection(double lidarAngleDegrees) {
    double fromPlusX = lidarAngleDegrees - LidarConstants.kAnglePlusXDegrees;
    double psi = Math.toRadians(LidarConstants.kYFollowsX ? fromPlusX : -fromPlusX);
    return new Translation2d(Math.cos(psi), Math.sin(psi));
  }

  /** Telemetria para conferir unidade e orientação do LiDAR (veja LidarConstants). */
  private void publishCalibrationData() {
    if (!scanning) {
      return;
    }
    scanData = lidarMini.getData();
    if (scanData == null) {
      return;
    }
    SmartDashboard.putNumber("Lidar/Dist 0 graus (m)", getDistanceMeters(scanData, 0, 3));
    SmartDashboard.putNumber("Lidar/Dist 90 graus (m)", getDistanceMeters(scanData, 90, 3));
    SmartDashboard.putNumber("Lidar/Dist 180 graus (m)", getDistanceMeters(scanData, 180, 3));
    SmartDashboard.putNumber("Lidar/Dist 270 graus (m)", getDistanceMeters(scanData, 270, 3));
  }

  /**
   * Atualiza o mapa com a varredura de 360 graus mais recente.
   *
   * Convencao confirmada:
   * 0 graus = frente (+X do robo); 90 = direita; 180 = tras;
   * 270 = esquerda (+Y do robo).
   *
   * A origem do raio e considerada no centro do robo. Se o LiDAR estiver
   * fisicamente deslocado do centro, adicionaremos o offset de montagem.
   *
   * @param map mapa de ocupacao da arena
   * @param robotPose pose do centro do robo no referencial do campo
   * @return quantidade de raios com leitura valida
   */
  public int updateArenaMap(ArenaMap map, Pose2d robotPose) {
    if (!scanning || map == null || robotPose == null) {
      return 0;
    }

    LidarMini.ScanData data = getCurrentScanData();
    if (data == null) {
      return 0;
    }

    Translation2d robotPosition = robotPose.getTranslation();
    int validRays = 0;

    // Amostragem de 1 grau para preencher a grade de 5 cm com mais consistencia.
    for (int angle = 0; angle < 360; angle += LidarConstants.kMapRayStepDegrees) {
      double distance = getDistanceMeters(data, angle, LidarConstants.kMapRayToleranceDegrees);

      if (distance < LidarConstants.kMinValidMeters
          || distance > LidarConstants.kMapMaxRangeMeters
          || Double.isNaN(distance)
          || Double.isInfinite(distance)) {
        continue;
      }

      // Angulo do sensor -> vetor no referencial do robo.
      Translation2d rayInRobotFrame =
          lidarAngleToRobotDirection(angle).times(distance);

      // Referencial do robo -> coordenadas fixas da arena.
      Translation2d rayInFieldFrame = robotPosition.plus(
          rayInRobotFrame.rotateBy(robotPose.getRotation())
      );

      // O segmento antes do retorno e livre; a extremidade e ocupada.
      map.markLidarRay(
          robotPosition.getX(),
          robotPosition.getY(),
          rayInFieldFrame.getX(),
          rayInFieldFrame.getY(),
          true
      );
      validRays++;
    }

    SmartDashboard.putNumber("ArenaMap/Raios validos", validRays);
    SmartDashboard.putNumber("ArenaMap/Celulas livres", map.countKnownFreeCells());
    SmartDashboard.putNumber("ArenaMap/Celulas ocupadas", map.countOccupiedCells());
    SmartDashboard.putNumber("ArenaMap/Celulas desconhecidas", map.countUnknownCells());
    return validRays;
  }

public double[] getFrontWallAlignmentMeasurements() {

  if (!scanning) {
      return new double[] {-1.0, -1.0, -1.0};
  }

  scanData = lidarMini.getData();

  if (scanData == null) {
      return new double[] {-1.0, -1.0, -1.0};
  }

  double left = getAverageWallDistance(
      scanData,
      (int) LidarConstants.kAnglePlusXDegrees - LidarConstants.kWallAngleOffsetDegrees
  );

  double right = getAverageWallDistance(
      scanData,
      (int) LidarConstants.kAnglePlusXDegrees + LidarConstants.kWallAngleOffsetDegrees
  );

  double center = getDistanceMeters(scanData, (int) LidarConstants.kAnglePlusXDegrees, 3);

  return new double[] {left, right, center};
}

/**
* Calcula a média de três raios próximos ao ângulo central.
*/
private double getAverageWallDistance(
  LidarMini.ScanData data,
  int centerAngle) {

  double sum = 0.0;
  int validSamples = 0;

  for (int offset = -LidarConstants.kWallSectorHalfWidthDegrees;
       offset <= LidarConstants.kWallSectorHalfWidthDegrees;
       offset += 5) {

      int angle = (centerAngle + offset + 360) % 360;

      double distance = getDistanceMeters(data, angle, 2);

      if (distance >= LidarConstants.kWallMinDistanceMeters
          && distance <= LidarConstants.kWallMaxDistanceMeters) {

          sum += distance;
          validSamples++;
      }
  }

  if (validSamples < 2) {
      return -1.0;
  }

  return sum / validSamples;
}

public Translation2d getClosestPointInSector(
        double centerAngleDegrees,
        int halfWidthDegrees) {

    LidarMini.ScanData data = getCurrentScanData();

    if (data == null) {
        return null;
    }

    double minDistance = Double.POSITIVE_INFINITY;
    int bestAngle = -1;

    for (int offset = -halfWidthDegrees;
         offset <= halfWidthDegrees;
         offset += LidarConstants.kSectorSampleStepDegrees) {

        int angle = normalizeLidarAngle(
                centerAngleDegrees + offset
        );

        double distance = getDistanceMeters(
                data,
                angle,
                LidarConstants.kRayToleranceDegrees
        );

        if (distance >= LidarConstants.kMinValidMeters
                && distance < minDistance) {

            minDistance = distance;
            bestAngle = angle;
        }
    }

    if (bestAngle < 0) {
        return null;
    }

    return lidarAngleToRobotDirection(bestAngle)
            .times(minDistance);
}
 /** Experimental swept disk check; assumes centered LiDAR and circular footprint. */
 public boolean isSweptCorridorClear(Translation2d direction, double radius, double length) {
  LidarMini.ScanData data = getCurrentScanData();
  double norm = direction.getNorm();
  if (data == null || !Double.isFinite(norm) || norm < 1e-6
      || !Double.isFinite(radius) || radius <= 0
      || !Double.isFinite(length) || length <= 0) return false;
  double ux = direction.getX()/norm, uy = direction.getY()/norm;
  int valid = 0;
  int[] sectors = new int[12];
  for (int angle = 0; angle < 360; angle += 2) {
    double distance = getDistanceMeters(data, angle, 1);
    if (!Double.isFinite(distance) || distance < LidarConstants.kMinValidMeters) continue;
    valid++;
    sectors[angle/30]++;
    if (distance > radius + length) continue;
    Translation2d ray = lidarAngleToRobotDirection(angle);
    double x = ray.getX()*distance, y = ray.getY()*distance;
    double t = Math.max(0, Math.min(length, x*ux + y*uy));
    double ex = x-t*ux, ey = y-t*uy;
    if (ex*ex + ey*ey <= radius*radius) return false;
  }
  if (valid < 90) return false;
  for (int count : sectors) if (count < 3) return false;
  return true;
}
}